package com.nuvio.tv.ui.dpad.widgets

import android.content.Context
import android.graphics.Color
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.RecyclerView
import com.nuvio.tv.R
import com.nuvio.tv.ui.dpad.container.DpadVerticalRecyclerView
import com.nuvio.tv.ui.dpad.theme.NuvioNativeThemeTokens

/**
 * TV-native modal dialog overlay that strictly traps D-pad focus inside its panel and dismisses
 * cleanly on Back press (replaces Compose `NuvioDialog`).
 */
class TvDialogOverlayView(
    context: Context,
    private val tokens: NuvioNativeThemeTokens,
    private val onDismiss: () -> Unit
) : FrameLayout(context) {

    val panelContainer = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(28), dp(24), dp(28), dp(24))
        background = roundedRectDrawable(
            fillColor = tokens.modal,
            cornerRadiusPx = dpF(16f),
            strokeColor = ColorUtils.setAlphaComponent(tokens.border, 0xAA),
            strokeWidthPx = dp(1)
        )
        elevation = dpF(24f)
    }

    private val titleView = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f)
        setTextColor(tokens.textPrimary)
        applyTvFont(tokens, bold = true)
        visibility = GONE
    }

    private val subtitleView = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        setTextColor(tokens.textSecondary)
        applyTvFont(tokens, bold = false)
        visibility = GONE
    }

    val bodyContainer = FrameLayout(context)

    val actionsRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.END
        visibility = GONE
    }

    init {
        setBackgroundColor(0xB8000000.toInt())
        isClickable = true
        isFocusable = true
        descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS

        panelContainer.addView(titleView, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        panelContainer.addView(subtitleView, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(6)
        })
        panelContainer.addView(bodyContainer, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(16)
        })
        panelContainer.addView(actionsRow, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(20)
        })

        addView(
            panelContainer,
            LayoutParams(dp(520), LayoutParams.WRAP_CONTENT, Gravity.CENTER)
        )
    }

    fun setHeader(title: CharSequence?, subtitle: CharSequence? = null) {
        if (!title.isNullOrBlank()) {
            titleView.text = title
            titleView.visibility = VISIBLE
        } else {
            titleView.visibility = GONE
        }
        if (!subtitle.isNullOrBlank()) {
            subtitleView.text = subtitle
            subtitleView.visibility = VISIBLE
        } else {
            subtitleView.visibility = GONE
        }
    }

    fun setPanelWidthDp(widthDp: Int) {
        (panelContainer.layoutParams as? LayoutParams)?.let { lp ->
            lp.width = dp(widthDp)
            panelContainer.layoutParams = lp
        }
    }

    fun addAction(
        label: CharSequence,
        isPrimary: Boolean = false,
        isDestructive: Boolean = false,
        onClick: () -> Unit
    ): TvActionButtonView {
        actionsRow.visibility = VISIBLE
        val btn = TvActionButtonView(context).apply {
            applyTheme(tokens)
            isPrimaryStyle = isPrimary
            isDestructiveStyle = isDestructive
            setLabel(label)
            setOnClickListener { onClick() }
        }
        actionsRow.addView(
            btn,
            LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                if (actionsRow.childCount > 0) marginStart = dp(12)
            }
        )
        return btn
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && event.keyCode == KeyEvent.KEYCODE_BACK) {
            onDismiss()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun focusSearch(focused: View?, direction: Int): View? {
        // Trap D-pad focus strictly inside this dialog overlay.
        val next = super.focusSearch(focused, direction)
        return if (next != null && isDescendant(next)) next else focused
    }

    private fun isDescendant(view: View): Boolean {
        var current = view.parent
        while (current != null) {
            if (current === this) return true
            current = current.parent
        }
        return false
    }
}

data class TvChoiceItem(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val selected: Boolean = false,
    val destructive: Boolean = false
)

/**
 * Reusable [DpadVerticalRecyclerView]-backed choice picker dialog used across Settings,
 * Poster Options, Library Lists, Episode Options, and Player pickers.
 */
object TvChoiceListDialog {

    fun buildView(
        context: Context,
        title: CharSequence,
        subtitle: CharSequence? = null,
        items: List<TvChoiceItem>,
        tokens: NuvioNativeThemeTokens,
        onSelect: (TvChoiceItem) -> Unit,
        onDismiss: () -> Unit
    ): TvDialogOverlayView {
        val overlay = TvDialogOverlayView(context, tokens, onDismiss)
        overlay.setHeader(title, subtitle)

        val listView = DpadVerticalRecyclerView(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                context.dp((items.size.coerceIn(1, 8) * 58).coerceAtMost(420))
            )
            configureVerticalLayout(itemSpacingPx = context.dp(6))
            onNavigateBack = {
                onDismiss()
                true
            }
            adapter = ChoiceAdapter(items, tokens) { item ->
                onSelect(item)
            }
        }
        overlay.bodyContainer.addView(listView)
        val initialIdx = items.indexOfFirst { it.selected }.coerceAtLeast(0)
        listView.post {
            if (items.isNotEmpty()) {
                listView.setSelectedPosition(initialIdx)
                listView.requestFocus()
            }
        }
        return overlay
    }

    private class ChoiceAdapter(
        private val items: List<TvChoiceItem>,
        private val tokens: NuvioNativeThemeTokens,
        private val onClick: (TvChoiceItem) -> Unit
    ) : RecyclerView.Adapter<ChoiceViewHolder>() {

        override fun getItemViewType(position: Int): Int = R.id.vt_dpad_simple_row

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ChoiceViewHolder {
            val row = LinearLayout(parent.context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                isFocusable = true
                isFocusableInTouchMode = true
                isClickable = true
                setPaddingRelative(dp(16), dp(12), dp(16), dp(12))
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
            return ChoiceViewHolder(row, tokens)
        }

        override fun onBindViewHolder(holder: ChoiceViewHolder, position: Int) {
            holder.bind(items[position], onClick)
        }

        override fun getItemCount(): Int = items.size
    }

    private class ChoiceViewHolder(
        private val container: LinearLayout,
        private val tokens: NuvioNativeThemeTokens
    ) : RecyclerView.ViewHolder(container) {

        private val textColumn = LinearLayout(container.context).apply {
            orientation = LinearLayout.VERTICAL
        }
        private val titleView = TextView(container.context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        private val subtitleView = TextView(container.context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        private val checkView = TextView(container.context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            text = "✓"
        }

        private var boundItem: TvChoiceItem? = null

        init {
            textColumn.addView(titleView)
            textColumn.addView(subtitleView)
            container.addView(textColumn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            container.addView(checkView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginStart = container.dp(12)
            })
            container.setOnFocusChangeListener { _, focused ->
                updateVisuals(focused)
            }
        }

        fun bind(item: TvChoiceItem, onClick: (TvChoiceItem) -> Unit) {
            boundItem = item
            titleView.text = item.title
            titleView.applyTvFont(tokens, bold = item.selected)
            if (item.subtitle.isNullOrBlank()) {
                subtitleView.visibility = View.GONE
            } else {
                subtitleView.text = item.subtitle
                subtitleView.visibility = View.VISIBLE
                subtitleView.applyTvFont(tokens, bold = false)
            }
            checkView.visibility = if (item.selected) View.VISIBLE else View.GONE
            container.setOnClickListener { onClick(item) }
            updateVisuals(container.isFocused)
        }

        private fun updateVisuals(focused: Boolean) {
            val item = boundItem
            val isDestructive = item?.destructive == true
            val isSelected = item?.selected == true
            val bg = when {
                focused && isDestructive -> tokens.error
                focused -> tokens.secondary
                isSelected -> tokens.focusBackground
                else -> tokens.surface
            }
            val fg = when {
                focused && isDestructive -> Color.WHITE
                focused -> tokens.onSecondary
                isDestructive -> tokens.error
                else -> tokens.textPrimary
            }
            val subFg = if (focused) ColorUtils.setAlphaComponent(fg, 0xCC) else tokens.textSecondary
            val stroke = if (focused) tokens.focusRing else Color.TRANSPARENT
            container.background = roundedRectDrawable(bg, container.dpF(10f), stroke, if (focused) container.dp(2) else 0)
            titleView.setTextColor(fg)
            subtitleView.setTextColor(subFg)
            checkView.setTextColor(fg)
        }
    }
}
