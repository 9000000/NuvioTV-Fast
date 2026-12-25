package com.nuvio.tv.ui.screens.settings.nativeengine

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.graphics.ColorUtils
import androidx.leanback.widget.BaseGridView
import androidx.leanback.widget.HorizontalGridView
import androidx.recyclerview.widget.RecyclerView
import com.nuvio.tv.ui.screens.settings.SettingsNoteTone

internal abstract class FastSettingsBaseViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
    var boundId: String? = null
    abstract fun applyTheme(theme: FastSettingsThemeStyle)
}

internal fun TextView.applySettingsFont(theme: FastSettingsThemeStyle, bold: Boolean = false) {
    val tf = theme.typeface
    if (tf != null) {
        setTypeface(tf, if (bold) Typeface.BOLD else Typeface.NORMAL)
    } else {
        setTypeface(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }
}

internal class SectionHeaderViewHolder(
    private val container: LinearLayout,
    private val titleView: TextView,
    private val descView: TextView
) : FastSettingsBaseViewHolder(container) {
    private var currentTheme: FastSettingsThemeStyle = FastSettingsThemeStyle()

    fun bind(item: FastSettingsRowItem.SectionHeader, theme: FastSettingsThemeStyle) {
        boundId = item.id
        currentTheme = theme
        titleView.text = item.title.uppercase()
        if (!item.description.isNullOrBlank()) {
            descView.text = item.description
            descView.visibility = View.VISIBLE
        } else {
            descView.visibility = View.GONE
        }
        applyTheme(theme)
    }

    override fun applyTheme(theme: FastSettingsThemeStyle) {
        currentTheme = theme
        titleView.setTextColor(theme.textTertiaryArgb)
        titleView.applySettingsFont(theme, bold = true)
        descView.setTextColor(theme.textTertiaryArgb)
        descView.applySettingsFont(theme, bold = false)
    }

    companion object {
        fun create(parent: ViewGroup): SectionHeaderViewHolder {
            val ctx = parent.context
            val container = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                setPaddingRelative(ctx.dpToPx(18f), ctx.dpToPx(14f), ctx.dpToPx(18f), ctx.dpToPx(4f))
                isFocusable = false
                isFocusableInTouchMode = false
            }
            val title = TextView(ctx).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                letterSpacing = 0.08f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            val desc = TextView(ctx).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setPadding(0, ctx.dpToPx(2f), 0, 0)
                visibility = View.GONE
            }
            container.addView(title)
            container.addView(desc)
            return SectionHeaderViewHolder(container, title, desc)
        }
    }
}

internal class NoteRowViewHolder(
    private val textView: TextView
) : FastSettingsBaseViewHolder(textView) {
    private var currentTone: SettingsNoteTone = SettingsNoteTone.Info

    fun bind(item: FastSettingsRowItem.Note, theme: FastSettingsThemeStyle) {
        boundId = item.id
        currentTone = item.tone
        val ctx = textView.context
        val startPad = ctx.dpToPx(18f + item.indentLevel * 18f)
        textView.setPaddingRelative(startPad, ctx.dpToPx(4f), ctx.dpToPx(18f), ctx.dpToPx(6f))
        textView.text = item.text
        applyTheme(theme)
    }

    override fun applyTheme(theme: FastSettingsThemeStyle) {
        textView.setTextColor(
            when (currentTone) {
                SettingsNoteTone.Info -> theme.textSecondaryArgb
                SettingsNoteTone.Warning -> theme.warningArgb
                SettingsNoteTone.Danger -> theme.errorArgb
            }
        )
        textView.applySettingsFont(theme, bold = false)
    }

    companion object {
        fun create(parent: ViewGroup): NoteRowViewHolder {
            val ctx = parent.context
            val tv = TextView(ctx).apply {
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                isFocusable = false
                isFocusableInTouchMode = false
            }
            return NoteRowViewHolder(tv)
        }
    }
}

internal class ToggleRowViewHolder(
    val root: LinearLayout,
    private val titleView: TextView,
    private val subtitleView: TextView,
    private val pillView: SettingsNativeTogglePillView,
    private val bgDrawable: SettingsFocusBackgroundDrawable,
    private val onRowFocused: (String) -> Unit
) : FastSettingsBaseViewHolder(root) {
    private var currentItem: FastSettingsRowItem.Toggle? = null
    private var currentTheme: FastSettingsThemeStyle = FastSettingsThemeStyle()

    init {
        root.background = bgDrawable
        root.isFocusable = true
        root.isFocusableInTouchMode = true
        root.isClickable = true
        root.onFocusChangeListener = View.OnFocusChangeListener { _, hasFocus ->
            refreshFocusVisual(hasFocus)
            if (hasFocus) {
                currentItem?.id?.let(onRowFocused)
            }
        }
        root.setOnClickListener {
            val item = currentItem ?: return@setOnClickListener
            if (item.enabled) item.onToggle()
        }
    }

    fun bind(item: FastSettingsRowItem.Toggle, theme: FastSettingsThemeStyle) {
        boundId = item.id
        currentItem = item
        currentTheme = theme
        val ctx = root.context
        val lp = root.layoutParams as? ViewGroup.MarginLayoutParams
        val startMargin = ctx.dpToPx(item.indentLevel * 18f)
        if (lp != null && lp.marginStart != startMargin) {
            lp.marginStart = startMargin
            root.layoutParams = lp
        }
        root.isFocusable = item.enabled
        root.isFocusableInTouchMode = item.enabled
        root.isClickable = item.enabled

        titleView.text = item.title
        if (!item.subtitle.isNullOrBlank()) {
            subtitleView.text = item.subtitle
            subtitleView.visibility = View.VISIBLE
        } else {
            subtitleView.visibility = View.GONE
        }
        pillView.checked = item.checked
        pillView.enabledVisual = item.enabled
        applyTheme(theme)
    }

    fun bindPayload(item: FastSettingsRowItem.Toggle, theme: FastSettingsThemeStyle) {
        currentItem = item
        currentTheme = theme
        pillView.checked = item.checked
        pillView.enabledVisual = item.enabled
        root.isFocusable = item.enabled
        root.isFocusableInTouchMode = item.enabled
        root.isClickable = item.enabled
        titleView.text = item.title
        if (!item.subtitle.isNullOrBlank()) {
            subtitleView.text = item.subtitle
            subtitleView.visibility = View.VISIBLE
        } else {
            subtitleView.visibility = View.GONE
        }
        refreshFocusVisual(root.hasFocus())
    }

    override fun applyTheme(theme: FastSettingsThemeStyle) {
        currentTheme = theme
        val enabled = currentItem?.enabled != false
        val alpha = if (enabled) 255 else 102
        titleView.setTextColor(ColorUtils.setAlphaComponent(theme.textPrimaryArgb, alpha))
        titleView.applySettingsFont(theme, bold = false)
        subtitleView.setTextColor(ColorUtils.setAlphaComponent(theme.textSecondaryArgb, alpha))
        subtitleView.applySettingsFont(theme, bold = false)
        pillView.accentColor = theme.secondaryArgb
        pillView.offTrackColor = theme.backgroundCardArgb
        pillView.borderColor = theme.borderArgb
        pillView.thumbOnColor = theme.onSecondaryArgb
        pillView.thumbOffColor = theme.textPrimaryArgb
        refreshFocusVisual(root.hasFocus())
    }

    private fun refreshFocusVisual(focused: Boolean) {
        val enabled = currentItem?.enabled != false
        bgDrawable.applyRowState(
            theme = currentTheme,
            focused = focused,
            selected = false,
            enabled = enabled,
            tallRow = false
        )
    }

    companion object {
        fun create(parent: ViewGroup, onRowFocused: (String) -> Unit): ToggleRowViewHolder {
            val ctx = parent.context
            val bg = SettingsFocusBackgroundDrawable(ctx.resources.displayMetrics.density)
            val root = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = ctx.dpToPx(60f)
                setPaddingRelative(ctx.dpToPx(18f), ctx.dpToPx(12f), ctx.dpToPx(18f), ctx.dpToPx(12f))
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
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            val subtitle = TextView(ctx).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                maxLines = 3
                ellipsize = TextUtils.TruncateAt.END
                setPadding(0, ctx.dpToPx(2f), 0, 0)
            }
            textCol.addView(title)
            textCol.addView(subtitle)

            val pill = SettingsNativeTogglePillView(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(ctx.dpToPx(44f), ctx.dpToPx(24f)).apply {
                    marginStart = ctx.dpToPx(14f)
                }
            }
            root.addView(textCol)
            root.addView(pill)
            return ToggleRowViewHolder(root, title, subtitle, pill, bg, onRowFocused)
        }
    }
}

internal class ActionOrCollapsibleViewHolder(
    val root: LinearLayout,
    private val leadingIcon: SettingsNativeIconView,
    private val titleView: TextView,
    private val subtitleView: TextView,
    private val valueView: TextView,
    private val trailingView: TextView,
    private val bgDrawable: SettingsFocusBackgroundDrawable,
    private val onRowFocused: (String) -> Unit
) : FastSettingsBaseViewHolder(root) {
    private var currentAction: FastSettingsRowItem.Action? = null
    private var currentCollapsible: FastSettingsRowItem.CollapsibleHeader? = null
    private var currentTheme: FastSettingsThemeStyle = FastSettingsThemeStyle()

    init {
        root.background = bgDrawable
        root.isFocusable = true
        root.isFocusableInTouchMode = true
        root.isClickable = true
        root.onFocusChangeListener = View.OnFocusChangeListener { _, hasFocus ->
            refreshVisual(hasFocus)
            if (hasFocus) {
                boundId?.let(onRowFocused)
            }
        }
        root.setOnClickListener {
            currentAction?.let { if (it.enabled) it.onClick() }
            currentCollapsible?.onToggle?.invoke()
        }
    }

    fun bindAction(item: FastSettingsRowItem.Action, theme: FastSettingsThemeStyle) {
        boundId = item.id
        currentAction = item
        currentCollapsible = null
        currentTheme = theme
        applyMarginsAndFocus(item.indentLevel, item.enabled)

        if (item.icon != FastSettingsIconKind.NONE) {
            leadingIcon.iconKind = item.icon
            leadingIcon.visibility = View.VISIBLE
        } else {
            leadingIcon.visibility = View.GONE
        }

        titleView.text = item.title
        if (!item.subtitle.isNullOrBlank()) {
            subtitleView.text = item.subtitle
            subtitleView.visibility = View.VISIBLE
        } else {
            subtitleView.visibility = View.GONE
        }
        if (!item.value.isNullOrBlank()) {
            valueView.text = item.value
            valueView.visibility = View.VISIBLE
        } else {
            valueView.visibility = View.GONE
        }
        when (item.trailingKind) {
            FastSettingsTrailingKind.CHEVRON -> {
                trailingView.text = "\u203A"
                trailingView.visibility = View.VISIBLE
            }
            FastSettingsTrailingKind.EXTERNAL -> {
                trailingView.text = "\u2197"
                trailingView.visibility = View.VISIBLE
            }
            FastSettingsTrailingKind.NONE -> {
                trailingView.visibility = View.GONE
            }
        }
        applyTheme(theme)
    }

    fun bindCollapsible(item: FastSettingsRowItem.CollapsibleHeader, theme: FastSettingsThemeStyle) {
        boundId = item.id
        currentAction = null
        currentCollapsible = item
        currentTheme = theme
        applyMarginsAndFocus(indentLevel = 0, enabled = true)

        if (item.icon != FastSettingsIconKind.NONE) {
            leadingIcon.iconKind = item.icon
            leadingIcon.visibility = View.VISIBLE
        } else {
            leadingIcon.visibility = View.GONE
        }
        titleView.text = item.title
        if (!item.subtitle.isNullOrBlank()) {
            subtitleView.text = item.subtitle
            subtitleView.visibility = View.VISIBLE
        } else {
            subtitleView.visibility = View.GONE
        }
        if (!item.value.isNullOrBlank()) {
            valueView.text = item.value
            valueView.visibility = View.VISIBLE
        } else {
            valueView.visibility = View.GONE
        }
        trailingView.text = if (item.expanded) "\u2304" else "\u203A"
        trailingView.visibility = View.VISIBLE
        applyTheme(theme)
    }

    private fun applyMarginsAndFocus(indentLevel: Int, enabled: Boolean) {
        val ctx = root.context
        val lp = root.layoutParams as? ViewGroup.MarginLayoutParams
        val startMargin = ctx.dpToPx(indentLevel * 18f)
        if (lp != null && lp.marginStart != startMargin) {
            lp.marginStart = startMargin
            root.layoutParams = lp
        }
        root.isFocusable = enabled
        root.isFocusableInTouchMode = enabled
        root.isClickable = enabled
    }

    override fun applyTheme(theme: FastSettingsThemeStyle) {
        currentTheme = theme
        refreshVisual(root.hasFocus())
    }

    private fun refreshVisual(focused: Boolean) {
        val theme = currentTheme
        val enabled = currentAction?.enabled != false
        val alpha = if (enabled) 255 else 102
        leadingIcon.tintColor = ColorUtils.setAlphaComponent(
            if (focused && enabled) theme.textPrimaryArgb else theme.textSecondaryArgb,
            alpha
        )
        titleView.setTextColor(ColorUtils.setAlphaComponent(theme.textPrimaryArgb, alpha))
        titleView.applySettingsFont(theme, bold = currentCollapsible != null)
        subtitleView.setTextColor(ColorUtils.setAlphaComponent(theme.textSecondaryArgb, alpha))
        subtitleView.applySettingsFont(theme, bold = false)
        val rawValColor = currentAction?.valueColorArgb ?: theme.textSecondaryArgb
        valueView.setTextColor(ColorUtils.setAlphaComponent(rawValColor, alpha))
        valueView.applySettingsFont(theme, bold = false)
        trailingView.setTextColor(ColorUtils.setAlphaComponent(theme.textTertiaryArgb, alpha))
        bgDrawable.applyRowState(
            theme = theme,
            focused = focused,
            selected = false,
            enabled = enabled,
            tallRow = false
        )
    }

    companion object {
        fun create(parent: ViewGroup, onRowFocused: (String) -> Unit): ActionOrCollapsibleViewHolder {
            val ctx = parent.context
            val bg = SettingsFocusBackgroundDrawable(ctx.resources.displayMetrics.density)
            val root = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = ctx.dpToPx(60f)
                setPaddingRelative(ctx.dpToPx(18f), ctx.dpToPx(12f), ctx.dpToPx(18f), ctx.dpToPx(12f))
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
            val icon = SettingsNativeIconView(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(ctx.dpToPx(22f), ctx.dpToPx(22f)).apply {
                    marginEnd = ctx.dpToPx(14f)
                }
                visibility = View.GONE
            }
            val textCol = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            val title = TextView(ctx).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            val subtitle = TextView(ctx).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                maxLines = 3
                ellipsize = TextUtils.TruncateAt.END
                setPadding(0, ctx.dpToPx(2f), 0, 0)
            }
            textCol.addView(title)
            textCol.addView(subtitle)

            val value = TextView(ctx).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                maxWidth = ctx.dpToPx(240f)
                setPaddingRelative(ctx.dpToPx(10f), 0, 0, 0)
                visibility = View.GONE
            }
            val trailing = TextView(ctx).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                gravity = Gravity.CENTER
                setPaddingRelative(ctx.dpToPx(10f), 0, 0, 0)
            }
            root.addView(icon)
            root.addView(textCol)
            root.addView(value)
            root.addView(trailing)
            return ActionOrCollapsibleViewHolder(root, icon, title, subtitle, value, trailing, bg, onRowFocused)
        }
    }
}

internal class SliderRowViewHolder(
    val root: LinearLayout,
    private val titleView: TextView,
    private val subtitleView: TextView,
    private val valueView: TextView,
    private val minusView: TextView,
    private val sliderBar: SettingsNativeSliderBarView,
    private val plusView: TextView,
    private val bgDrawable: SettingsFocusBackgroundDrawable,
    private val onRowFocused: (String) -> Unit
) : FastSettingsBaseViewHolder(root) {
    private var currentItem: FastSettingsRowItem.Slider? = null
    private var currentTheme: FastSettingsThemeStyle = FastSettingsThemeStyle()

    init {
        root.background = bgDrawable
        root.isFocusable = true
        root.isFocusableInTouchMode = true
        root.onFocusChangeListener = View.OnFocusChangeListener { _, hasFocus ->
            refreshVisual(hasFocus)
            if (hasFocus) {
                currentItem?.id?.let(onRowFocused)
            }
        }
        root.setOnKeyListener { view, keyCode, event ->
            val item = currentItem ?: return@setOnKeyListener false
            if (!item.enabled || event.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
            val isRtl = view.layoutDirection == View.LAYOUT_DIRECTION_RTL
            when (keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> {
                    if (isRtl) item.onIncrease() else item.onDecrease()
                    true
                }
                KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    if (isRtl) item.onDecrease() else item.onIncrease()
                    true
                }
                else -> false
            }
        }
    }

    fun bind(item: FastSettingsRowItem.Slider, theme: FastSettingsThemeStyle) {
        boundId = item.id
        currentItem = item
        currentTheme = theme
        val ctx = root.context
        val lp = root.layoutParams as? ViewGroup.MarginLayoutParams
        val startMargin = ctx.dpToPx(item.indentLevel * 18f)
        if (lp != null && lp.marginStart != startMargin) {
            lp.marginStart = startMargin
            root.layoutParams = lp
        }
        root.isFocusable = item.enabled
        root.isFocusableInTouchMode = item.enabled
        titleView.text = item.title
        if (!item.subtitle.isNullOrBlank()) {
            subtitleView.text = item.subtitle
            subtitleView.visibility = View.VISIBLE
        } else {
            subtitleView.visibility = View.GONE
        }
        valueView.text = item.valueText
        sliderBar.progressFraction = item.progressFraction
        sliderBar.enabledVisual = item.enabled
        applyTheme(theme)
    }

    override fun applyTheme(theme: FastSettingsThemeStyle) {
        currentTheme = theme
        refreshVisual(root.hasFocus())
    }

    private fun refreshVisual(focused: Boolean) {
        val theme = currentTheme
        val enabled = currentItem?.enabled != false
        val alpha = if (enabled) 255 else 102
        titleView.setTextColor(ColorUtils.setAlphaComponent(theme.textPrimaryArgb, alpha))
        titleView.applySettingsFont(theme, bold = false)
        subtitleView.setTextColor(ColorUtils.setAlphaComponent(theme.textSecondaryArgb, alpha))
        subtitleView.applySettingsFont(theme, bold = false)
        valueView.setTextColor(ColorUtils.setAlphaComponent(if (focused) theme.secondaryArgb else theme.textPrimaryArgb, alpha))
        valueView.applySettingsFont(theme, bold = true)
        minusView.setTextColor(ColorUtils.setAlphaComponent(theme.textSecondaryArgb, alpha))
        plusView.setTextColor(ColorUtils.setAlphaComponent(theme.textSecondaryArgb, alpha))
        sliderBar.activeColor = theme.secondaryArgb
        sliderBar.trackColor = ColorUtils.setAlphaComponent(theme.textPrimaryArgb, 48)
        sliderBar.thumbColor = if (focused) theme.textPrimaryArgb else theme.secondaryArgb
        bgDrawable.applyRowState(
            theme = theme,
            focused = focused,
            selected = false,
            enabled = enabled,
            tallRow = true
        )
    }

    companion object {
        fun create(parent: ViewGroup, onRowFocused: (String) -> Unit): SliderRowViewHolder {
            val ctx = parent.context
            val bg = SettingsFocusBackgroundDrawable(ctx.resources.displayMetrics.density)
            val root = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPaddingRelative(ctx.dpToPx(18f), ctx.dpToPx(12f), ctx.dpToPx(18f), ctx.dpToPx(12f))
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
            val headerRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
            val titleCol = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            val title = TextView(ctx).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            val subtitle = TextView(ctx).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setPadding(0, ctx.dpToPx(2f), 0, 0)
            }
            titleCol.addView(title)
            titleCol.addView(subtitle)

            val value = TextView(ctx).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setPaddingRelative(ctx.dpToPx(12f), 0, 0, 0)
            }
            headerRow.addView(titleCol)
            headerRow.addView(value)

            val barRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ctx.dpToPx(28f)
                ).apply {
                    topMargin = ctx.dpToPx(6f)
                }
            }
            val minus = TextView(ctx).apply {
                text = "\u2212"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(ctx.dpToPx(24f), ViewGroup.LayoutParams.MATCH_PARENT)
            }
            val bar = SettingsNativeSliderBarView(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                    marginStart = ctx.dpToPx(6f)
                    marginEnd = ctx.dpToPx(6f)
                }
            }
            val plus = TextView(ctx).apply {
                text = "+"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(ctx.dpToPx(24f), ViewGroup.LayoutParams.MATCH_PARENT)
            }
            barRow.addView(minus)
            barRow.addView(bar)
            barRow.addView(plus)
            root.addView(headerRow)
            root.addView(barRow)
            return SliderRowViewHolder(root, title, subtitle, value, minus, bar, plus, bg, onRowFocused)
        }
    }
}

internal class ChoiceStripRowViewHolder(
    val root: LinearLayout,
    private val titleView: TextView,
    private val subtitleView: TextView,
    val chipGrid: HorizontalGridView,
    private val chipAdapter: ChoiceChipAdapter,
    private val onRowFocused: (String) -> Unit
) : FastSettingsBaseViewHolder(root) {
    private var currentItem: FastSettingsRowItem.ChoiceStrip? = null

    fun isFirstChipFocused(): Boolean {
        val focused = chipGrid.findFocus() ?: return true
        val holder = chipGrid.findContainingViewHolder(focused) ?: return true
        return holder.bindingAdapterPosition <= 0
    }

    fun focusSelectedChip(): Boolean {
        val item = currentItem ?: return false
        val idx = item.chips.indexOfFirst { it.id == item.selectedId }.let { if (it >= 0) it else 0 }
        if (idx !in item.chips.indices) return false
        chipGrid.setSelectedPosition(idx)
        val vh = chipGrid.findViewHolderForAdapterPosition(idx)
        if (vh != null) {
            return vh.itemView.requestFocus()
        }
        return chipGrid.requestFocus()
    }

    fun bind(item: FastSettingsRowItem.ChoiceStrip, theme: FastSettingsThemeStyle) {
        boundId = item.id
        currentItem = item
        val ctx = root.context
        val lp = root.layoutParams as? ViewGroup.MarginLayoutParams
        val startMargin = ctx.dpToPx(item.indentLevel * 18f)
        if (lp != null && lp.marginStart != startMargin) {
            lp.marginStart = startMargin
            root.layoutParams = lp
        }
        titleView.text = item.title
        titleView.visibility = if (item.title.isBlank()) View.GONE else View.VISIBLE
        if (!item.subtitle.isNullOrBlank()) {
            subtitleView.text = item.subtitle
            subtitleView.visibility = View.VISIBLE
        } else {
            subtitleView.visibility = View.GONE
        }
        chipAdapter.submit(
            chips = item.chips,
            selectedId = item.selectedId,
            enabled = item.enabled,
            theme = theme,
            onSelect = item.onSelect,
            onAnyChipFocused = { onRowFocused(item.id) }
        )
        applyTheme(theme)
    }

    override fun applyTheme(theme: FastSettingsThemeStyle) {
        titleView.setTextColor(theme.textPrimaryArgb)
        titleView.applySettingsFont(theme, bold = true)
        subtitleView.setTextColor(theme.textSecondaryArgb)
        subtitleView.applySettingsFont(theme, bold = false)
        chipAdapter.updateTheme(theme)
    }

    companion object {
        fun create(parent: ViewGroup, onRowFocused: (String) -> Unit): ChoiceStripRowViewHolder {
            val ctx = parent.context
            val root = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                clipChildren = false
                clipToPadding = false
                setPaddingRelative(ctx.dpToPx(18f), ctx.dpToPx(10f), ctx.dpToPx(18f), ctx.dpToPx(10f))
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
            }
            val title = TextView(ctx).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            val subtitle = TextView(ctx).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setPadding(0, ctx.dpToPx(2f), 0, 0)
            }
            val chipAdapter = ChoiceChipAdapter()
            val grid = HorizontalGridView(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ctx.dpToPx(50f)
                ).apply {
                    topMargin = ctx.dpToPx(8f)
                }
                setNumRows(1)
                setRowHeight(ctx.dpToPx(46f))
                setItemSpacing(ctx.dpToPx(10f))
                windowAlignment = BaseGridView.WINDOW_ALIGN_NO_EDGE
                windowAlignmentOffset = 0
                windowAlignmentOffsetPercent = BaseGridView.WINDOW_ALIGN_OFFSET_PERCENT_DISABLED
                itemAlignmentOffset = 0
                itemAlignmentOffsetPercent = 0f
                clipChildren = false
                clipToPadding = false
                itemAnimator = null
                adapter = chipAdapter
            }
            root.addView(title)
            root.addView(subtitle)
            root.addView(grid)
            return ChoiceStripRowViewHolder(root, title, subtitle, grid, chipAdapter, onRowFocused)
        }
    }
}

internal class ChoiceChipViewHolder(
    val root: LinearLayout,
    val swatchDot: View,
    val labelView: TextView,
    val bgDrawable: SettingsFocusBackgroundDrawable
) : RecyclerView.ViewHolder(root)

internal class ChoiceChipAdapter : RecyclerView.Adapter<ChoiceChipViewHolder>() {
    private var chips: List<FastSettingsChoiceChip> = emptyList()
    private var selectedId: String = ""
    private var enabled: Boolean = true
    private var theme: FastSettingsThemeStyle = FastSettingsThemeStyle()
    private var onSelect: (String) -> Unit = {}
    private var onAnyChipFocused: () -> Unit = {}

    fun submit(
        chips: List<FastSettingsChoiceChip>,
        selectedId: String,
        enabled: Boolean,
        theme: FastSettingsThemeStyle,
        onSelect: (String) -> Unit,
        onAnyChipFocused: () -> Unit
    ) {
        val listChanged = this.chips != chips
        val selectionChanged = this.selectedId != selectedId || this.enabled != enabled || this.theme != theme
        this.chips = chips
        this.selectedId = selectedId
        this.enabled = enabled
        this.theme = theme
        this.onSelect = onSelect
        this.onAnyChipFocused = onAnyChipFocused
        if (listChanged || selectionChanged) {
            notifyDataSetChanged()
        }
    }

    fun updateTheme(newTheme: FastSettingsThemeStyle) {
        if (theme == newTheme) return
        theme = newTheme
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = chips.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ChoiceChipViewHolder {
        val ctx = parent.context
        val bg = SettingsFocusBackgroundDrawable(ctx.resources.displayMetrics.density)
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = bg
            setPaddingRelative(ctx.dpToPx(14f), ctx.dpToPx(8f), ctx.dpToPx(14f), ctx.dpToPx(8f))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ctx.dpToPx(42f)
            )
            isFocusable = true
            isFocusableInTouchMode = true
            isClickable = true
        }
        val dot = View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ctx.dpToPx(14f), ctx.dpToPx(14f)).apply {
                marginEnd = ctx.dpToPx(8f)
            }
            visibility = View.GONE
        }
        val label = TextView(ctx).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        root.addView(dot)
        root.addView(label)
        return ChoiceChipViewHolder(root, dot, label, bg)
    }

    override fun onBindViewHolder(holder: ChoiceChipViewHolder, position: Int) {
        val chip = chips[position]
        val isSelected = chip.id == selectedId
        holder.root.isFocusable = enabled
        holder.root.isFocusableInTouchMode = enabled
        holder.root.isClickable = enabled
        holder.labelView.text = chip.label

        if (chip.swatchColorArgb != null) {
            holder.swatchDot.visibility = View.VISIBLE
            holder.swatchDot.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(chip.swatchColorArgb)
                setStroke(holder.root.context.dpToPx(1f), ColorUtils.setAlphaComponent(Color.WHITE, 90))
            }
        } else {
            holder.swatchDot.visibility = View.GONE
        }

        fun applyVisual(focused: Boolean) {
            holder.bgDrawable.applyRowState(
                theme = theme,
                focused = focused,
                selected = isSelected,
                enabled = enabled,
                isTopBarTab = false
            )
            if (focused) {
                holder.bgDrawable.fillColor = theme.secondaryArgb
                holder.bgDrawable.invalidateSelf()
                holder.labelView.setTextColor(theme.onSecondaryArgb)
            } else if (isSelected) {
                holder.labelView.setTextColor(theme.textPrimaryArgb)
            } else {
                holder.labelView.setTextColor(theme.textSecondaryArgb)
            }
            holder.labelView.applySettingsFont(theme, bold = isSelected || focused)
        }

        applyVisual(holder.root.hasFocus())
        holder.root.onFocusChangeListener = View.OnFocusChangeListener { _, hasFocus ->
            applyVisual(hasFocus)
            if (hasFocus) onAnyChipFocused()
        }
        holder.root.setOnClickListener {
            if (enabled) onSelect(chip.id)
        }
    }
}

internal class ButtonRowViewHolder(
    val container: FrameLayout,
    val buttonBox: LinearLayout,
    private val iconView: SettingsNativeIconView,
    private val labelView: TextView,
    private val bgDrawable: SettingsFocusBackgroundDrawable,
    private val onRowFocused: (String) -> Unit
) : FastSettingsBaseViewHolder(container) {
    private var currentItem: FastSettingsRowItem.ButtonRow? = null
    private var currentTheme: FastSettingsThemeStyle = FastSettingsThemeStyle()

    init {
        buttonBox.background = bgDrawable
        buttonBox.isFocusable = true
        buttonBox.isFocusableInTouchMode = true
        buttonBox.isClickable = true
        buttonBox.onFocusChangeListener = View.OnFocusChangeListener { _, hasFocus ->
            refreshVisual(hasFocus)
            if (hasFocus) {
                currentItem?.id?.let(onRowFocused)
            }
        }
        buttonBox.setOnClickListener {
            val item = currentItem ?: return@setOnClickListener
            if (item.enabled) item.onClick()
        }
    }

    fun bind(item: FastSettingsRowItem.ButtonRow, theme: FastSettingsThemeStyle) {
        boundId = item.id
        currentItem = item
        currentTheme = theme
        val ctx = container.context
        container.setPaddingRelative(ctx.dpToPx(18f + item.indentLevel * 18f), ctx.dpToPx(6f), ctx.dpToPx(18f), ctx.dpToPx(6f))
        buttonBox.isFocusable = item.enabled
        buttonBox.isFocusableInTouchMode = item.enabled
        buttonBox.isClickable = item.enabled
        iconView.iconKind = item.icon
        iconView.visibility = if (item.icon == FastSettingsIconKind.NONE) View.GONE else View.VISIBLE
        labelView.text = item.text
        applyTheme(theme)
    }

    override fun applyTheme(theme: FastSettingsThemeStyle) {
        currentTheme = theme
        refreshVisual(buttonBox.hasFocus())
    }

    private fun refreshVisual(focused: Boolean) {
        val enabled = currentItem?.enabled != false
        val alpha = if (enabled) 255 else 102
        iconView.tintColor = ColorUtils.setAlphaComponent(currentTheme.textSecondaryArgb, alpha)
        labelView.setTextColor(ColorUtils.setAlphaComponent(currentTheme.textPrimaryArgb, alpha))
        labelView.applySettingsFont(currentTheme, bold = true)
        bgDrawable.applyRowState(
            theme = currentTheme,
            focused = focused,
            selected = false,
            enabled = enabled
        )
    }

    companion object {
        fun create(parent: ViewGroup, onRowFocused: (String) -> Unit): ButtonRowViewHolder {
            val ctx = parent.context
            val bg = SettingsFocusBackgroundDrawable(ctx.resources.displayMetrics.density)
            val container = FrameLayout(ctx).apply {
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
            }
            val button = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPaddingRelative(ctx.dpToPx(18f), ctx.dpToPx(10f), ctx.dpToPx(18f), ctx.dpToPx(10f))
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
            val icon = SettingsNativeIconView(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(ctx.dpToPx(18f), ctx.dpToPx(18f)).apply {
                    marginEnd = ctx.dpToPx(8f)
                }
            }
            val label = TextView(ctx).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            button.addView(icon)
            button.addView(label)
            container.addView(button)
            return ButtonRowViewHolder(container, button, icon, label, bg, onRowFocused)
        }
    }
}

internal class ComposeSlotViewHolder(
    val composeView: ComposeView
) : FastSettingsBaseViewHolder(composeView) {
    private var lastContentKey: Any? = null

    fun bind(item: FastSettingsRowItem.ComposeSlot) {
        boundId = item.id
        val desiredHeight = if (item.fillViewport) {
            ViewGroup.LayoutParams.MATCH_PARENT
        } else {
            ViewGroup.LayoutParams.WRAP_CONTENT
        }
        val lp = composeView.layoutParams
        if (lp != null && lp.height != desiredHeight) {
            lp.height = desiredHeight
            composeView.layoutParams = lp
        }
        if (lastContentKey != item.contentKey) {
            lastContentKey = item.contentKey
            composeView.setContent { item.content() }
        }
    }

    override fun applyTheme(theme: FastSettingsThemeStyle) = Unit

    companion object {
        fun create(parent: ViewGroup): ComposeSlotViewHolder {
            val cv = ComposeView(parent.context).apply {
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            }
            return ComposeSlotViewHolder(cv)
        }
    }
}
