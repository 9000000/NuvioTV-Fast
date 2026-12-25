package com.nuvio.tv.ui.screens.settings.nativeengine

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.text.TextUtils
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.leanback.widget.BaseGridView
import androidx.leanback.widget.HorizontalGridView
import androidx.leanback.widget.VerticalGridView
import androidx.recyclerview.widget.RecyclerView
import com.nuvio.tv.domain.model.SettingsUiStyle
import com.nuvio.tv.ui.screens.settings.SettingsCategory

internal const val SETTINGS_RAIL_HOLD_SELECT_DEBOUNCE_MS = 180L

internal class FastSettingsRailItemViewHolder(
    val root: LinearLayout,
    val divider: View,
    val itemRow: LinearLayout,
    val zenIndicator: View,
    val iconView: SettingsNativeIconView,
    val titleView: TextView,
    val chevronView: TextView,
    val bgDrawable: SettingsFocusBackgroundDrawable
) : RecyclerView.ViewHolder(root)

/**
 * Shared native adapter rendering BOTH:
 * - Vertical Left Rail (`CLASSIC` & `ZEN` styles)
 * - Horizontal Top Bar (`HORIZON` style)
 * with zero Compose recomposition on D-pad focus changes.
 */
internal class FastSettingsRailAdapter(
    private var isHorizontalBar: Boolean,
    private var theme: FastSettingsThemeStyle,
    private val onCategoryFocused: (category: SettingsCategory, immediate: Boolean) -> Unit,
    private val onCategoryClicked: (SettingsCategory) -> Unit
) : RecyclerView.Adapter<FastSettingsRailItemViewHolder>() {

    private var entries: List<FastSettingsRailEntry> = emptyList()
    private var selectedCategory: SettingsCategory? = null
    private var isHoldingNavKeyProvider: () -> Boolean = { false }

    fun setHoldingProvider(provider: () -> Boolean) {
        isHoldingNavKeyProvider = provider
    }

    fun currentEntries(): List<FastSettingsRailEntry> = entries

    fun indexOfCategory(category: SettingsCategory): Int =
        entries.indexOfFirst { it.category == category }

    fun submit(
        newEntries: List<FastSettingsRailEntry>,
        newSelected: SettingsCategory,
        newTheme: FastSettingsThemeStyle,
        horizontalBar: Boolean
    ) {
        val structuralChanged = entries != newEntries || isHorizontalBar != horizontalBar
        val visualChanged = selectedCategory != newSelected || theme != newTheme
        entries = newEntries
        selectedCategory = newSelected
        theme = newTheme
        isHorizontalBar = horizontalBar
        if (structuralChanged || visualChanged) {
            notifyDataSetChanged()
        }
    }

    override fun getItemCount(): Int = entries.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): FastSettingsRailItemViewHolder {
        val ctx = parent.context
        val bg = SettingsFocusBackgroundDrawable(ctx.resources.displayMetrics.density)

        val root = LinearLayout(ctx).apply {
            orientation = if (isHorizontalBar) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                if (isHorizontalBar) ViewGroup.LayoutParams.WRAP_CONTENT else ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        }

        val divider = View(ctx).apply {
            layoutParams = if (isHorizontalBar) {
                LinearLayout.LayoutParams(ctx.dpToPx(1f), ctx.dpToPx(20f)).apply {
                    marginEnd = ctx.dpToPx(8f)
                }
            } else {
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ctx.dpToPx(1f)).apply {
                    marginStart = ctx.dpToPx(18f)
                    marginEnd = ctx.dpToPx(18f)
                    bottomMargin = ctx.dpToPx(10f)
                }
            }
            visibility = View.GONE
        }

        val itemRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = bg
            isFocusable = true
            isFocusableInTouchMode = true
            isClickable = true
            layoutParams = if (isHorizontalBar) {
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            } else {
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ctx.dpToPx(50f))
            }
            if (isHorizontalBar) {
                setPaddingRelative(ctx.dpToPx(16f), ctx.dpToPx(10f), ctx.dpToPx(16f), ctx.dpToPx(10f))
            } else {
                setPaddingRelative(ctx.dpToPx(16f), ctx.dpToPx(10f), ctx.dpToPx(16f), ctx.dpToPx(10f))
            }
        }

        val zenIndicator = View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ctx.dpToPx(3f), ctx.dpToPx(16f)).apply {
                marginEnd = ctx.dpToPx(10f)
            }
            visibility = View.GONE
        }
        val icon = SettingsNativeIconView(ctx).apply {
            val sizePx = ctx.dpToPx(if (isHorizontalBar) 16f else 18f)
            layoutParams = LinearLayout.LayoutParams(sizePx, sizePx).apply {
                marginEnd = ctx.dpToPx(if (isHorizontalBar) 8f else 10f)
            }
        }
        val title = TextView(ctx).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (isHorizontalBar) 13.5f else 15f)
            isSingleLine = true
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = if (isHorizontalBar) {
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            } else {
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
        }
        val chevron = TextView(ctx).apply {
            text = "\u203A"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setPaddingRelative(ctx.dpToPx(8f), 0, 0, 0)
            visibility = View.GONE
        }

        itemRow.addView(zenIndicator)
        itemRow.addView(icon)
        itemRow.addView(title)
        itemRow.addView(chevron)
        root.addView(divider)
        root.addView(itemRow)

        return FastSettingsRailItemViewHolder(root, divider, itemRow, zenIndicator, icon, title, chevron, bg)
    }

    override fun onBindViewHolder(holder: FastSettingsRailItemViewHolder, position: Int) {
        val entry = entries[position]
        val isSelected = entry.category == selectedCategory
        val isZen = theme.uiStyle == SettingsUiStyle.ZEN

        holder.divider.visibility = if (entry.startsNewGroup) View.VISIBLE else View.GONE
        holder.divider.setBackgroundColor(theme.borderArgb)

        holder.iconView.iconKind = entry.icon
        holder.titleView.text = entry.title
        holder.zenIndicator.visibility = if (!isHorizontalBar && isZen) View.VISIBLE else View.GONE
        holder.chevronView.visibility = if (!isHorizontalBar && !theme.isFlat) View.VISIBLE else View.GONE

        fun refreshVisual(focused: Boolean) {
            holder.bgDrawable.applyRowState(
                theme = theme,
                focused = focused,
                selected = isSelected,
                enabled = true,
                isTopBarTab = isHorizontalBar,
                isRailButton = !isHorizontalBar
            )
            if (!isHorizontalBar && isZen) {
                holder.zenIndicator.background = GradientDrawable().apply {
                    cornerRadius = holder.root.context.dpToPxFloat(4f)
                    setColor(if (isSelected) theme.secondaryArgb else Color.TRANSPARENT)
                }
            }
            val fgColor = when {
                isHorizontalBar && focused -> theme.onSecondaryArgb
                focused || isSelected -> theme.textPrimaryArgb
                else -> theme.textSecondaryArgb
            }
            holder.iconView.tintColor = fgColor
            holder.titleView.setTextColor(fgColor)
            holder.titleView.applySettingsFont(theme, bold = focused || isSelected)
            holder.chevronView.setTextColor(theme.textTertiaryArgb)
        }

        refreshVisual(holder.itemRow.hasFocus())
        holder.itemRow.onFocusChangeListener = View.OnFocusChangeListener { _, hasFocus ->
            refreshVisual(hasFocus)
            if (hasFocus) {
                onCategoryFocused(entry.category, !isHoldingNavKeyProvider())
            }
        }
        holder.itemRow.setOnClickListener {
            onCategoryClicked(entry.category)
        }
    }
}

/**
 * Native Leanback [VerticalGridView] for the Left Settings Rail (`CLASSIC` & `ZEN` styles).
 */
internal class FastSettingsRailGridView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : VerticalGridView(context, attrs, defStyleAttr) {

    var onNavigateToDetail: (() -> Boolean)? = null
    var onNavigateToSidebar: (() -> Boolean)? = null

    var isHoldingVerticalKey: Boolean = false
        private set
    private var lastRepeatAtMs: Long = 0L

    init {
        setNumColumns(1)
        focusScrollStrategy = BaseGridView.FOCUS_SCROLL_ALIGNED
        windowAlignment = BaseGridView.WINDOW_ALIGN_BOTH_EDGE
        windowAlignmentOffset = context.dpToPx(64f)
        windowAlignmentOffsetPercent = BaseGridView.WINDOW_ALIGN_OFFSET_PERCENT_DISABLED
        itemAlignmentOffset = 0
        itemAlignmentOffsetPercent = 0f
        setVerticalSpacing(context.dpToPx(8f))
        clipToPadding = false
        clipChildren = false
        descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        itemAnimator = null
        setItemViewCacheSize(4)
        setSmoothScrollSpeedFactor(2.4f)
    }

    fun focusCategory(category: SettingsCategory): Boolean {
        val railAdapter = adapter as? FastSettingsRailAdapter ?: return false
        val idx = railAdapter.indexOfCategory(category).let { if (it >= 0) it else 0 }
        if (idx !in 0 until railAdapter.itemCount) return false
        setSelectedPosition(idx)
        val vh = findViewHolderForAdapterPosition(idx) as? FastSettingsRailItemViewHolder
        if (vh != null) {
            return vh.itemRow.requestFocus()
        }
        post {
            if (!isAttachedToWindow) return@post
            val deferred = findViewHolderForAdapterPosition(idx) as? FastSettingsRailItemViewHolder
            deferred?.itemRow?.requestFocus() ?: requestFocus()
        }
        return true
    }

    override fun dispatchKeyEvent(event: KeyEvent?): Boolean {
        if (event == null) return false
        if (event.action == KeyEvent.ACTION_UP) {
            if (event.keyCode == KeyEvent.KEYCODE_DPAD_UP || event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                isHoldingVerticalKey = false
            }
            return super.dispatchKeyEvent(event)
        }
        if (event.action == KeyEvent.ACTION_DOWN) {
            val isRtl = layoutDirection == LAYOUT_DIRECTION_RTL
            val toDetailKey = if (isRtl) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
            val toSidebarKey = if (isRtl) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                    if (event.repeatCount > 0) {
                        isHoldingVerticalKey = true
                        val now = SystemClock.uptimeMillis()
                        if (now - lastRepeatAtMs < 95L) return true
                        lastRepeatAtMs = now
                    } else {
                        isHoldingVerticalKey = false
                        lastRepeatAtMs = SystemClock.uptimeMillis()
                    }
                }
                toDetailKey -> {
                    if (onNavigateToDetail?.invoke() == true) return true
                }
                toSidebarKey -> {
                    if (event.repeatCount == 0 && onNavigateToSidebar?.invoke() == true) return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }
}

/**
 * Native Leanback [HorizontalGridView] for the Top Tab Bar (`HORIZON` style).
 */
internal class FastSettingsTopBarGridView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : HorizontalGridView(context, attrs, defStyleAttr) {

    var onNavigateToDetail: (() -> Boolean)? = null
    var onNavigateToSidebar: (() -> Boolean)? = null

    var isHoldingHorizontalKey: Boolean = false
        private set
    private var lastRepeatAtMs: Long = 0L

    init {
        setNumRows(1)
        focusScrollStrategy = BaseGridView.FOCUS_SCROLL_ALIGNED
        windowAlignment = BaseGridView.WINDOW_ALIGN_NO_EDGE
        windowAlignmentOffset = context.dpToPx(24f)
        windowAlignmentOffsetPercent = BaseGridView.WINDOW_ALIGN_OFFSET_PERCENT_DISABLED
        itemAlignmentOffset = 0
        itemAlignmentOffsetPercent = 0f
        setItemSpacing(context.dpToPx(8f))
        clipToPadding = false
        clipChildren = false
        descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        itemAnimator = null
        setItemViewCacheSize(6)
    }

    fun focusCategory(category: SettingsCategory): Boolean {
        val railAdapter = adapter as? FastSettingsRailAdapter ?: return false
        val idx = railAdapter.indexOfCategory(category).let { if (it >= 0) it else 0 }
        if (idx !in 0 until railAdapter.itemCount) return false
        setSelectedPosition(idx)
        val vh = findViewHolderForAdapterPosition(idx) as? FastSettingsRailItemViewHolder
        if (vh != null) {
            return vh.itemRow.requestFocus()
        }
        post {
            if (!isAttachedToWindow) return@post
            val deferred = findViewHolderForAdapterPosition(idx) as? FastSettingsRailItemViewHolder
            deferred?.itemRow?.requestFocus() ?: requestFocus()
        }
        return true
    }

    override fun dispatchKeyEvent(event: KeyEvent?): Boolean {
        if (event == null) return false
        if (event.action == KeyEvent.ACTION_UP) {
            if (event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT || event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                isHoldingHorizontalKey = false
            }
            return super.dispatchKeyEvent(event)
        }
        if (event.action == KeyEvent.ACTION_DOWN) {
            val isRtl = layoutDirection == LAYOUT_DIRECTION_RTL
            val toSidebarKey = if (isRtl) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    if (event.keyCode == toSidebarKey && selectedPosition <= 0 && event.repeatCount == 0) {
                        if (onNavigateToSidebar?.invoke() == true) return true
                    }
                    if (event.repeatCount > 0) {
                        isHoldingHorizontalKey = true
                        val now = SystemClock.uptimeMillis()
                        if (now - lastRepeatAtMs < 95L) return true
                        lastRepeatAtMs = now
                    } else {
                        isHoldingHorizontalKey = false
                        lastRepeatAtMs = SystemClock.uptimeMillis()
                    }
                }
                KeyEvent.KEYCODE_DPAD_DOWN -> {
                    if (onNavigateToDetail?.invoke() == true) return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }
}
