package com.nuvio.tv.ui.screens.settings.nativeengine

import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.leanback.widget.BaseGridView
import androidx.leanback.widget.VerticalGridView
import androidx.recyclerview.widget.RecyclerView
import com.nuvio.tv.ui.leanback.pool.LeanbackPoolManager

internal class ChoiceOptionViewHolder(
    val root: LinearLayout,
    val titleView: TextView,
    val descView: TextView,
    val warningView: TextView,
    val trailingView: TextView,
    val checkView: TextView,
    val bgDrawable: SettingsFocusBackgroundDrawable
) : RecyclerView.ViewHolder(root)

internal class FastSettingsChoiceAdapter(
    private var theme: FastSettingsThemeStyle,
    private val onOptionClick: (Int) -> Unit
) : RecyclerView.Adapter<ChoiceOptionViewHolder>() {

    private var options: List<FastSettingsOptionItem> = emptyList()

    fun submit(newOptions: List<FastSettingsOptionItem>, newTheme: FastSettingsThemeStyle) {
        if (options == newOptions && theme == newTheme) return
        options = newOptions
        theme = newTheme
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = options.size

    override fun getItemViewType(position: Int): Int =
        LeanbackPoolManager.VIEW_TYPE_SETTINGS_CHOICE_OPTION

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ChoiceOptionViewHolder {
        val ctx = parent.context
        val bg = SettingsFocusBackgroundDrawable(ctx.resources.displayMetrics.density).apply {
            pillCorners = false
            cornerRadiusPx = ctx.dpToPxFloat(10f)
        }
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = bg
            isFocusable = true
            isFocusableInTouchMode = true
            isClickable = true
            setPaddingRelative(ctx.dpToPx(16f), ctx.dpToPx(14f), ctx.dpToPx(16f), ctx.dpToPx(14f))
            layoutParams = RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val textCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val title = TextView(ctx).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        val desc = TextView(ctx).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, ctx.dpToPx(3f), 0, 0)
            visibility = View.GONE
        }
        val warning = TextView(ctx).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, ctx.dpToPx(3f), 0, 0)
            visibility = View.GONE
        }
        textCol.addView(title)
        textCol.addView(desc)
        textCol.addView(warning)

        val trailing = TextView(ctx).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setPaddingRelative(ctx.dpToPx(10f), 0, 0, 0)
            visibility = View.GONE
        }
        val check = TextView(ctx).apply {
            text = "\u2713"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setPaddingRelative(ctx.dpToPx(12f), 0, 0, 0)
            visibility = View.GONE
        }
        root.addView(textCol)
        root.addView(trailing)
        root.addView(check)
        return ChoiceOptionViewHolder(root, title, desc, warning, trailing, check, bg)
    }

    override fun onBindViewHolder(holder: ChoiceOptionViewHolder, position: Int) {
        val option = options[position]
        holder.titleView.text = option.title
        if (!option.description.isNullOrBlank()) {
            holder.descView.text = option.description
            holder.descView.visibility = View.VISIBLE
        } else {
            holder.descView.visibility = View.GONE
        }
        if (!option.warning.isNullOrBlank()) {
            holder.warningView.text = option.warning
            holder.warningView.visibility = View.VISIBLE
        } else {
            holder.warningView.visibility = View.GONE
        }
        if (!option.trailing.isNullOrBlank()) {
            holder.trailingView.text = option.trailing
            holder.trailingView.visibility = View.VISIBLE
        } else {
            holder.trailingView.visibility = View.GONE
        }
        holder.checkView.visibility = if (option.isSelected) View.VISIBLE else View.GONE

        fun applyVisual(focused: Boolean) {
            holder.bgDrawable.pillCorners = false
            holder.bgDrawable.cornerRadiusPx = holder.root.context.dpToPxFloat(10f)
            holder.bgDrawable.fillColor = when {
                focused -> theme.focusFillArgb
                option.isSelected -> theme.selectedFillArgb
                else -> theme.backgroundCardArgb
            }
            holder.bgDrawable.strokeColor = if (focused) theme.focusRingArgb else android.graphics.Color.TRANSPARENT
            holder.bgDrawable.strokeWidthPx = if (focused) holder.root.context.dpToPxFloat(1.5f) else 0f
            holder.bgDrawable.invalidateSelf()

            holder.titleView.setTextColor(if (option.isSelected) theme.secondaryArgb else theme.textPrimaryArgb)
            holder.titleView.applySettingsFont(theme, bold = option.isSelected || focused)
            holder.descView.setTextColor(theme.textSecondaryArgb)
            holder.descView.applySettingsFont(theme, bold = false)
            holder.warningView.setTextColor(theme.warningArgb)
            holder.warningView.applySettingsFont(theme, bold = false)
            holder.trailingView.setTextColor(theme.textSecondaryArgb)
            holder.checkView.setTextColor(theme.secondaryArgb)
        }

        applyVisual(holder.root.hasFocus())
        holder.root.onFocusChangeListener = View.OnFocusChangeListener { _, hasFocus ->
            applyVisual(hasFocus)
        }
        holder.root.setOnClickListener {
            val pos = holder.bindingAdapterPosition
            if (pos in options.indices) {
                onOptionClick(pos)
            }
        }
    }
}

/**
 * Native Leanback [VerticalGridView] option picker hosted inside [com.nuvio.tv.ui.components.NuvioDialog].
 * Delivers 60fps scrolling for long option dialogs (38 languages, subtitle fonts, addons, audio tracks).
 */
@Composable
internal fun FastSettingsNativeChoiceList(
    options: List<FastSettingsOptionItem>,
    initialSelectedIndex: Int,
    maxHeight: Dp,
    onOptionClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = rememberFastSettingsThemeStyle()
    val pool = remember { LeanbackPoolManager.createSettingsPool() }
    val latestOnClick = androidx.compose.runtime.rememberUpdatedState(onOptionClick)
    val adapter = remember(pool) {
        FastSettingsChoiceAdapter(
            theme = theme,
            onOptionClick = { idx -> latestOnClick.value(idx) }
        )
    }

    AndroidView(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = maxHeight),
        factory = { ctx ->
            VerticalGridView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                setNumColumns(1)
                setVerticalSpacing(ctx.dpToPx(8f))
                setPaddingRelative(0, ctx.dpToPx(4f), 0, ctx.dpToPx(4f))
                clipToPadding = false
                clipChildren = false
                focusScrollStrategy = BaseGridView.FOCUS_SCROLL_ALIGNED
                windowAlignment = BaseGridView.WINDOW_ALIGN_BOTH_EDGE
                windowAlignmentOffset = ctx.dpToPx(48f)
                windowAlignmentOffsetPercent = BaseGridView.WINDOW_ALIGN_OFFSET_PERCENT_DISABLED
                itemAlignmentOffset = 0
                itemAlignmentOffsetPercent = 0f
                itemAnimator = null
                setItemViewCacheSize(4)
                setSmoothScrollSpeedFactor(2.4f)
                setRecycledViewPool(pool)
                adapter.submit(options, theme)
                this.adapter = adapter

                val safeIdx = initialSelectedIndex.coerceIn(0, (options.size - 1).coerceAtLeast(0))
                if (options.isNotEmpty()) {
                    setSelectedPosition(safeIdx)
                    post {
                        if (!isAttachedToWindow) return@post
                        val vh = findViewHolderForAdapterPosition(safeIdx)
                        vh?.itemView?.requestFocus() ?: requestFocus()
                    }
                }
            }
        },
        update = { grid ->
            adapter.submit(options, theme)
            if (grid.adapter !== adapter) {
                grid.adapter = adapter
            }
        }
    )
}
