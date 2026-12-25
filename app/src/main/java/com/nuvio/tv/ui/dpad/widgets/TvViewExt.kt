package com.nuvio.tv.ui.dpad.widgets

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.View
import android.widget.TextView
import com.nuvio.tv.ui.dpad.theme.NuvioNativeThemeTokens

fun Context.dp(value: Float): Int =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics).toInt()

fun Context.dp(value: Int): Int = dp(value.toFloat())

fun Context.dpF(value: Float): Float =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)

fun View.dp(value: Float): Int = context.dp(value)
fun View.dp(value: Int): Int = context.dp(value)
fun View.dpF(value: Float): Float = context.dpF(value)

fun roundedRectDrawable(
    fillColor: Int,
    cornerRadiusPx: Float,
    strokeColor: Int = 0,
    strokeWidthPx: Int = 0
): GradientDrawable = GradientDrawable().apply {
    shape = GradientDrawable.RECTANGLE
    cornerRadius = cornerRadiusPx
    setColor(fillColor)
    if (strokeWidthPx > 0 && strokeColor != 0) {
        setStroke(strokeWidthPx, strokeColor)
    }
}

fun pillDrawable(
    fillColor: Int,
    strokeColor: Int = 0,
    strokeWidthPx: Int = 0
): GradientDrawable = roundedRectDrawable(
    fillColor = fillColor,
    cornerRadiusPx = 999f,
    strokeColor = strokeColor,
    strokeWidthPx = strokeWidthPx
)

fun TextView.applyTvFont(tokens: NuvioNativeThemeTokens, bold: Boolean = false) {
    val tf = tokens.typeface
    if (tf != null) {
        setTypeface(tf, if (bold) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
    } else if (bold) {
        setTypeface(typeface, android.graphics.Typeface.BOLD)
    }
}

fun View.animateTvFocusScale(focused: Boolean, scale: Float = 1.04f, animated: Boolean = true) {
    val target = if (focused) scale else 1f
    if (!animated) {
        animate().cancel()
        scaleX = target
        scaleY = target
        return
    }
    animate().cancel()
    animate()
        .scaleX(target)
        .scaleY(target)
        .setDuration(if (focused) 120L else 95L)
        .start()
}
