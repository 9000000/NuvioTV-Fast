package com.nuvio.tv.ui.dpad.screens.player

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import androidx.core.content.res.ResourcesCompat
import androidx.media3.common.text.Cue
import com.nuvio.tv.R
import com.nuvio.tv.core.player.SubtitleFontStore
import com.nuvio.tv.core.player.SubtitleFonts
import com.nuvio.tv.data.local.SubtitleStyleSettings

/**
 * Pure Android Canvas + [StaticLayout] subtitle renderer replacing Compose
 * `StyledSubtitleOverlay`, `StyledSubtitle`, `StyledSubtitlePresenter`, and `MpvSubtitleText`.
 *
 * Supports outlined/shadowed/boxed text, custom fonts (built-in & user-installed via
 * [SubtitleFontStore]), Top/Middle/Bottom placement, dynamic control-bar [liftPx], and RTL text.
 */
class NativeStyledSubtitleOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    enum class VerticalSlot { TOP, MIDDLE, BOTTOM }

    data class SubtitleLineBlock(
        val text: CharSequence,
        val vertical: VerticalSlot = VerticalSlot.BOTTOM,
        val alignment: Layout.Alignment = Layout.Alignment.ALIGN_CENTER
    )

    private var blocks: List<SubtitleLineBlock> = emptyList()
    private var style: SubtitleStyleSettings = SubtitleStyleSettings()
    private var liftPx: Float = 0f
    private var hiddenByTts: Boolean = false
    private var cachedFontId: String? = null
    private var cachedTypeface: Typeface = Typeface.DEFAULT

    private val fillPaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    private val strokePaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val bgRect = RectF()

    init {
        isFocusable = false
        isClickable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun setExoCues(cues: List<Cue>) {
        val next = cues.mapNotNull { cue ->
            val raw = cue.text?.toString()?.trim() ?: return@mapNotNull null
            if (raw.isEmpty()) return@mapNotNull null
            val vertical = when {
                cue.line != Cue.DIMEN_UNSET && cue.lineType == Cue.LINE_TYPE_FRACTION && cue.line < 0.35f -> VerticalSlot.TOP
                cue.line != Cue.DIMEN_UNSET && cue.lineType == Cue.LINE_TYPE_FRACTION && cue.line < 0.65f -> VerticalSlot.MIDDLE
                else -> VerticalSlot.BOTTOM
            }
            val align = cue.textAlignment ?: Layout.Alignment.ALIGN_CENTER
            SubtitleLineBlock(text = raw, vertical = vertical, alignment = align)
        }
        if (next != blocks) {
            blocks = next
            invalidate()
        }
    }

    fun setPlainTextSubtitle(text: String?) {
        val cleaned = text?.trim().orEmpty()
        val next = if (cleaned.isEmpty()) emptyList() else listOf(SubtitleLineBlock(cleaned))
        if (next != blocks) {
            blocks = next
            invalidate()
        }
    }

    fun updateStyle(newStyle: SubtitleStyleSettings, newLiftPx: Float, hideVisualSubtitles: Boolean) {
        val changed = newStyle != style || newLiftPx != liftPx || hideVisualSubtitles != hiddenByTts
        style = newStyle
        liftPx = newLiftPx
        hiddenByTts = hideVisualSubtitles
        if (cachedFontId != newStyle.fontId) {
            cachedFontId = newStyle.fontId
            cachedTypeface = resolveTypeface(newStyle.fontId)
        }
        if (changed) invalidate()
    }

    private fun resolveTypeface(fontId: String): Typeface {
        val store = SubtitleFontStore.get(context)
        store.cachedTypeface(fontId)?.let { return it }
        return when (fontId) {
            SubtitleFonts.PHIMMOI -> runCatching { ResourcesCompat.getFont(context, R.font.fontphimmoi) }.getOrNull() ?: Typeface.DEFAULT
            SubtitleFonts.OSWALD -> runCatching { ResourcesCompat.getFont(context, R.font.oswald) }.getOrNull() ?: Typeface.DEFAULT
            SubtitleFonts.SERIF -> Typeface.SERIF
            SubtitleFonts.MONO -> Typeface.MONOSPACE
            else -> Typeface.DEFAULT
        }
    }

    override fun onDraw(canvas: Canvas) {
        if (hiddenByTts || blocks.isEmpty() || width <= 0 || height <= 0) return

        val baseSp = 24f * (style.size.coerceIn(50, 220) / 100f)
        val textSizePx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, baseSp, resources.displayMetrics)
        val unit = textSizePx / 24f
        val padX = 10f * unit
        val padY = 5f * unit
        val sideInset = width * 0.06f
        val maxTextWidth = (width - sideInset * 2f - padX * 2f).toInt().coerceAtLeast(1)

        val tf = if (style.bold) Typeface.create(cachedTypeface, Typeface.BOLD) else cachedTypeface
        fillPaint.typeface = tf
        fillPaint.textSize = textSizePx
        fillPaint.color = style.textColor
        fillPaint.isFakeBoldText = style.bold && !tf.isBold
        if (style.shadowEnabled) {
            val shadowAlpha = ((style.shadowOpacity.coerceIn(0, 100) / 100f) * 255f).toInt().coerceIn(0, 255)
            val shadowColor = (shadowAlpha shl 24)
            val radius = (style.shadowSize.coerceIn(1, 12) * 1.5f)
            fillPaint.setShadowLayer(radius, radius * 0.6f, radius * 0.8f, shadowColor)
        } else {
            fillPaint.clearShadowLayer()
        }

        val drawOutline = style.outlineEnabled && style.outlineWidth > 0
        if (drawOutline) {
            strokePaint.typeface = tf
            strokePaint.textSize = textSizePx
            strokePaint.color = style.outlineColor
            strokePaint.isFakeBoldText = fillPaint.isFakeBoldText
            strokePaint.strokeWidth = (style.outlineWidth.coerceIn(1, 15) * 1.4f * unit).coerceAtLeast(1f)
        }

        val drawBg = Color.alpha(style.backgroundColor) > 0
        if (drawBg) {
            bgPaint.color = style.backgroundColor
        }
        val bgRadiusPx = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            style.backgroundRadius.coerceIn(0, 24).toFloat(),
            resources.displayMetrics
        )

        val paddingBottomPx = (height * (style.verticalOffset / 400f)).coerceAtLeast(0f)
        val baseFraction = (0.06f + style.verticalOffset / 250f).coerceIn(0f, 0.4f)
        val availableH = (height - paddingBottomPx).coerceAtLeast(1f)
        val effectiveFraction = if (liftPx > 0f) {
            maxOf(baseFraction, (liftPx - paddingBottomPx) / availableH).coerceIn(0f, 0.5f)
        } else {
            baseFraction
        }
        val bottomInsetPx = paddingBottomPx + availableH * effectiveFraction
        val topInsetPx = height * 0.08f

        var bottomCursorY = height - bottomInsetPx
        var topCursorY = topInsetPx

        for (block in blocks) {
            val fillLayout = buildStaticLayout(block.text, fillPaint, maxTextWidth, block.alignment)
            val strokeLayout = if (drawOutline) {
                buildStaticLayout(block.text, strokePaint, maxTextWidth, block.alignment)
            } else {
                null
            }
            val blockHeight = fillLayout.height.toFloat()
            val yTop = when (block.vertical) {
                VerticalSlot.TOP -> {
                    val y = topCursorY
                    topCursorY += blockHeight + padY * 2f + 4f * unit
                    y
                }
                VerticalSlot.MIDDLE -> (height - blockHeight) / 2f
                VerticalSlot.BOTTOM -> {
                    val y = bottomCursorY - blockHeight - padY * 2f
                    bottomCursorY = y - 4f * unit
                    y
                }
            }

            val leftOffset = sideInset + padX
            if (drawBg) {
                var minLeft = Float.MAX_VALUE
                var maxRight = 0f
                for (i in 0 until fillLayout.lineCount) {
                    minLeft = minOf(minLeft, fillLayout.getLineLeft(i))
                    maxRight = maxOf(maxRight, fillLayout.getLineRight(i))
                }
                if (minLeft < maxRight) {
                    bgRect.set(
                        leftOffset + minLeft - padX,
                        yTop - padY,
                        leftOffset + maxRight + padX,
                        yTop + blockHeight + padY
                    )
                    canvas.drawRoundRect(bgRect, bgRadiusPx, bgRadiusPx, bgPaint)
                }
            }

            canvas.save()
            canvas.translate(leftOffset, yTop)
            strokeLayout?.draw(canvas)
            fillLayout.draw(canvas)
            canvas.restore()
        }
    }

    private fun buildStaticLayout(
        text: CharSequence,
        paint: TextPaint,
        maxWidth: Int,
        alignment: Layout.Alignment
    ): StaticLayout {
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, maxWidth)
            .setAlignment(alignment)
            .setIncludePad(false)
            .setLineSpacing(0f, 1.08f)
            .build()
    }
}
