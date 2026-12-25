package com.nuvio.tv.ui.dpad.screens.settings

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.nuvio.tv.R
import com.nuvio.tv.ui.dpad.container.DpadRowRecyclerView
import com.nuvio.tv.ui.dpad.theme.NuvioNativeThemeTokens
import com.nuvio.tv.ui.dpad.widgets.TvDialogOverlayView
import com.nuvio.tv.ui.dpad.widgets.applyTvFont
import com.nuvio.tv.ui.dpad.widgets.dp
import com.nuvio.tv.ui.dpad.widgets.dpF

/**
 * Declarative row model for the pure Android View + [com.nuvio.tv.ui.dpad.container.DpadVerticalRecyclerView]
 * Settings engine. Replaces ~65 legacy Compose settings screens with zero-alloc reusable ViewHolders.
 */
sealed interface SettingsRowItem {
    val id: String

    data class SectionHeader(
        override val id: String,
        val title: String
    ) : SettingsRowItem

    data class Toggle(
        override val id: String,
        val title: String,
        val subtitle: String? = null,
        val checked: Boolean,
        val onToggle: (Boolean) -> Unit
    ) : SettingsRowItem

    data class Choice(
        override val id: String,
        val title: String,
        val subtitle: String? = null,
        val currentValue: String,
        val onClick: () -> Unit
    ) : SettingsRowItem

    data class Action(
        override val id: String,
        val title: String,
        val subtitle: String? = null,
        val badge: String? = null,
        val destructive: Boolean = false,
        val onClick: () -> Unit
    ) : SettingsRowItem

    data class InfoCard(
        override val id: String,
        val title: String,
        val body: String,
        val highlight: Boolean = false
    ) : SettingsRowItem

    data class ColorSwatchRow(
        override val id: String,
        val title: String,
        val swatches: List<Swatch>,
        val onSelect: (String) -> Unit
    ) : SettingsRowItem {
        data class Swatch(
            val key: String,
            val label: String,
            val colorArgb: Int,
            val selected: Boolean
        )
    }
}

/**
 * Reusable [ListAdapter] rendering [SettingsRowItem]s inside a [com.nuvio.tv.ui.dpad.container.DpadVerticalRecyclerView].
 */
class SettingsDpadAdapter(
    private val tokensProvider: () -> NuvioNativeThemeTokens
) : ListAdapter<SettingsRowItem, RecyclerView.ViewHolder>(DIFF) {

    override fun getItemViewType(position: Int): Int = when (getItem(position)) {
        is SettingsRowItem.SectionHeader -> VT_HEADER
        is SettingsRowItem.Toggle -> VT_TOGGLE
        is SettingsRowItem.Choice -> VT_CHOICE
        is SettingsRowItem.Action -> VT_ACTION
        is SettingsRowItem.InfoCard -> VT_INFO
        is SettingsRowItem.ColorSwatchRow -> VT_SWATCHES
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val ctx = parent.context
        return when (viewType) {
            VT_HEADER -> {
                val tv = TextView(ctx).apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setPaddingRelative(ctx.dp(6), ctx.dp(14), ctx.dp(6), ctx.dp(4))
                    isFocusable = false
                    layoutParams = RecyclerView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                }
                HeaderVH(tv, tokensProvider)
            }
            VT_INFO -> InfoVH(buildCardContainer(ctx, focusable = false), tokensProvider)
            VT_SWATCHES -> SwatchRowVH(ctx, tokensProvider)
            else -> StandardRowVH(buildCardContainer(ctx, focusable = true), tokensProvider)
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = getItem(position)) {
            is SettingsRowItem.SectionHeader -> (holder as HeaderVH).bind(item)
            is SettingsRowItem.InfoCard -> (holder as InfoVH).bind(item)
            is SettingsRowItem.ColorSwatchRow -> (holder as SwatchRowVH).bind(item)
            is SettingsRowItem.Toggle -> (holder as StandardRowVH).bindToggle(item)
            is SettingsRowItem.Choice -> (holder as StandardRowVH).bindChoice(item)
            is SettingsRowItem.Action -> (holder as StandardRowVH).bindAction(item)
        }
    }

    private fun buildCardContainer(ctx: Context, focusable: Boolean): LinearLayout =
        LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isFocusable = focusable
            isFocusableInTouchMode = focusable
            isClickable = focusable
            setPaddingRelative(ctx.dp(18), ctx.dp(13), ctx.dp(18), ctx.dp(13))
            layoutParams = RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

    private class HeaderVH(
        private val tv: TextView,
        private val tokensProvider: () -> NuvioNativeThemeTokens
    ) : RecyclerView.ViewHolder(tv) {
        fun bind(item: SettingsRowItem.SectionHeader) {
            val tokens = tokensProvider()
            tv.text = item.title.uppercase()
            tv.setTextColor(tokens.primary)
            tv.applyTvFont(tokens, bold = true)
        }
    }

    private class InfoVH(
        private val container: LinearLayout,
        private val tokensProvider: () -> NuvioNativeThemeTokens
    ) : RecyclerView.ViewHolder(container) {
        private val col = LinearLayout(container.context).apply { orientation = LinearLayout.VERTICAL }
        private val titleTv = TextView(container.context).apply { setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f) }
        private val bodyTv = TextView(container.context).apply { setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f) }

        init {
            col.addView(titleTv)
            col.addView(bodyTv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = container.dp(4)
            })
            container.addView(col, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }

        fun bind(item: SettingsRowItem.InfoCard) {
            val tokens = tokensProvider()
            titleTv.text = item.title
            titleTv.setTextColor(if (item.highlight) tokens.primary else tokens.textPrimary)
            titleTv.applyTvFont(tokens, bold = true)
            bodyTv.text = item.body
            bodyTv.setTextColor(tokens.textSecondary)
            bodyTv.applyTvFont(tokens)
            container.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = container.dpF(12f)
                setColor(tokens.backgroundElevated)
                setStroke(container.dp(1), if (item.highlight) tokens.primary else tokens.border)
            }
        }
    }

    private class StandardRowVH(
        private val container: LinearLayout,
        private val tokensProvider: () -> NuvioNativeThemeTokens
    ) : RecyclerView.ViewHolder(container) {

        private val textCol = LinearLayout(container.context).apply { orientation = LinearLayout.VERTICAL }
        private val titleTv = TextView(container.context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        private val subTv = TextView(container.context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        private val valuePill = TextView(container.context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setPaddingRelative(container.dp(12), ctxDp(5), container.dp(12), ctxDp(5))
            gravity = Gravity.CENTER
        }

        private var isDestructive = false

        private fun ctxDp(v: Int): Int = container.dp(v)

        init {
            textCol.addView(titleTv)
            textCol.addView(subTv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = container.dp(2)
            })
            container.addView(textCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            container.addView(valuePill, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginStart = container.dp(14)
            })
            container.setOnFocusChangeListener { _, focused -> applyCardStyle(focused) }
        }

        fun bindToggle(item: SettingsRowItem.Toggle) {
            isDestructive = false
            val tokens = tokensProvider()
            bindTexts(item.title, item.subtitle, tokens)
            valuePill.visibility = View.VISIBLE
            valuePill.text = if (item.checked) "ON" else "OFF"
            valuePill.setTextColor(if (item.checked) tokens.onSecondary else tokens.textSecondary)
            valuePill.applyTvFont(tokens, bold = true)
            valuePill.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = container.dpF(12f)
                setColor(if (item.checked) tokens.secondary else tokens.backgroundElevated)
                setStroke(container.dp(1), if (item.checked) tokens.secondary else tokens.border)
            }
            container.setOnClickListener { item.onToggle(!item.checked) }
            applyCardStyle(container.hasFocus())
        }

        fun bindChoice(item: SettingsRowItem.Choice) {
            isDestructive = false
            val tokens = tokensProvider()
            bindTexts(item.title, item.subtitle, tokens)
            valuePill.visibility = View.VISIBLE
            valuePill.text = item.currentValue
            valuePill.setTextColor(tokens.textPrimary)
            valuePill.applyTvFont(tokens, bold = true)
            valuePill.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = container.dpF(8f)
                setColor(tokens.backgroundElevated)
                setStroke(container.dp(1), tokens.border)
            }
            container.setOnClickListener { item.onClick() }
            applyCardStyle(container.hasFocus())
        }

        fun bindAction(item: SettingsRowItem.Action) {
            isDestructive = item.destructive
            val tokens = tokensProvider()
            bindTexts(item.title, item.subtitle, tokens)
            if (!item.badge.isNullOrBlank()) {
                valuePill.visibility = View.VISIBLE
                valuePill.text = item.badge
                valuePill.setTextColor(tokens.primary)
                valuePill.applyTvFont(tokens, bold = true)
                valuePill.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = container.dpF(8f)
                    setColor(tokens.backgroundElevated)
                }
            } else {
                valuePill.visibility = View.VISIBLE
                valuePill.text = "›"
                valuePill.setTextColor(tokens.textSecondary)
                valuePill.background = null
            }
            container.setOnClickListener { item.onClick() }
            applyCardStyle(container.hasFocus())
        }

        private fun bindTexts(title: String, subtitle: String?, tokens: NuvioNativeThemeTokens) {
            titleTv.text = title
            titleTv.setTextColor(if (isDestructive) tokens.error else tokens.textPrimary)
            titleTv.applyTvFont(tokens, bold = true)
            if (!subtitle.isNullOrBlank()) {
                subTv.text = subtitle
                subTv.setTextColor(tokens.textSecondary)
                subTv.applyTvFont(tokens)
                subTv.visibility = View.VISIBLE
            } else {
                subTv.visibility = View.GONE
            }
        }

        private fun applyCardStyle(focused: Boolean) {
            val tokens = tokensProvider()
            container.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = container.dpF(12f)
                setColor(if (focused) tokens.focusBackground else tokens.backgroundCard)
                setStroke(
                    if (focused) container.dp(2) else container.dp(1),
                    when {
                        focused && isDestructive -> tokens.error
                        focused -> tokens.focusRing
                        else -> tokens.border
                    }
                )
            }
        }
    }

    private class SwatchRowVH(
        ctx: Context,
        private val tokensProvider: () -> NuvioNativeThemeTokens
    ) : RecyclerView.ViewHolder(
        LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(ctx.dp(4), ctx.dp(6), ctx.dp(4), ctx.dp(8))
            layoutParams = RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
    ) {
        private val container = itemView as LinearLayout
        private val titleTv = TextView(ctx).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPaddingRelative(ctx.dp(4), 0, 0, ctx.dp(8))
        }
        private val row = DpadRowRecyclerView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ctx.dp(64))
            configureAlignmentAndSpacing(
                startPaddingPx = ctx.dp(4),
                endPaddingPx = ctx.dp(16),
                verticalPaddingPx = ctx.dp(4),
                itemSpacingPx = ctx.dp(10)
            )
        }

        init {
            container.addView(titleTv)
            container.addView(row)
        }

        fun bind(item: SettingsRowItem.ColorSwatchRow) {
            val tokens = tokensProvider()
            titleTv.text = item.title
            titleTv.setTextColor(tokens.textPrimary)
            titleTv.applyTvFont(tokens, bold = true)
            row.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
                override fun getItemCount(): Int = item.swatches.size
                override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
                    val pCtx = parent.context
                    val chip = LinearLayout(pCtx).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        isFocusable = true
                        isFocusableInTouchMode = true
                        setPaddingRelative(pCtx.dp(12), pCtx.dp(8), pCtx.dp(14), pCtx.dp(8))
                        layoutParams = RecyclerView.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            pCtx.dp(44)
                        )
                    }
                    val dot = View(pCtx).apply { id = android.R.id.icon }
                    val lbl = TextView(pCtx).apply {
                        id = android.R.id.text1
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    }
                    chip.addView(dot, LinearLayout.LayoutParams(pCtx.dp(18), pCtx.dp(18)).apply { marginEnd = pCtx.dp(8) })
                    chip.addView(lbl)
                    return object : RecyclerView.ViewHolder(chip) {}
                }

                override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
                    val sw = item.swatches[position]
                    val chip = holder.itemView as LinearLayout
                    val dot = chip.findViewById<View>(android.R.id.icon)
                    val lbl = chip.findViewById<TextView>(android.R.id.text1)
                    dot.background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(sw.colorArgb)
                        setStroke(chip.dp(1), Color.WHITE)
                    }
                    lbl.text = if (sw.selected) "✓ ${sw.label}" else sw.label
                    lbl.setTextColor(tokens.textPrimary)
                    lbl.applyTvFont(tokens, bold = sw.selected)
                    fun style(focused: Boolean) {
                        chip.background = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = chip.dpF(22f)
                            setColor(if (focused) tokens.focusBackground else if (sw.selected) tokens.backgroundElevated else tokens.backgroundCard)
                            setStroke(if (focused) chip.dp(2) else chip.dp(1), if (focused) tokens.focusRing else if (sw.selected) tokens.primary else tokens.border)
                        }
                    }
                    style(chip.hasFocus())
                    chip.setOnFocusChangeListener { _, f -> style(f) }
                    chip.setOnClickListener { item.onSelect(sw.key) }
                }
            }
        }
    }

    private companion object {
        const val VT_HEADER = 1
        const val VT_TOGGLE = 2
        const val VT_CHOICE = 3
        const val VT_ACTION = 4
        const val VT_INFO = 5
        const val VT_SWATCHES = 6

        val DIFF = object : DiffUtil.ItemCallback<SettingsRowItem>() {
            override fun areItemsTheSame(oldItem: SettingsRowItem, newItem: SettingsRowItem): Boolean =
                oldItem.id == newItem.id

            override fun areContentsTheSame(oldItem: SettingsRowItem, newItem: SettingsRowItem): Boolean =
                oldItem == newItem
        }
    }
}

/**
 * Native TV text-input dialog built on [TvDialogOverlayView] for URLs, API keys, hex colors, etc.
 */
object TvTextInputDialog {
    fun buildView(
        context: Context,
        title: CharSequence,
        subtitle: CharSequence? = null,
        initialValue: String = "",
        hint: String = "",
        isPassword: Boolean = false,
        tokens: NuvioNativeThemeTokens,
        onConfirm: (String) -> Unit,
        onDismiss: () -> Unit
    ): TvDialogOverlayView {
        val overlay = TvDialogOverlayView(context, tokens, onDismiss)
        overlay.setHeader(title, subtitle)

        val edit = EditText(context).apply {
            setText(initialValue)
            setHint(hint)
            setTextColor(tokens.textPrimary)
            setHintTextColor(tokens.textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_DONE
            inputType = if (isPassword) {
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            } else {
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            }
            setPaddingRelative(context.dp(14), context.dp(12), context.dp(14), context.dp(12))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = context.dpF(10f)
                setColor(tokens.backgroundCard)
                setStroke(context.dp(1), tokens.border)
            }
        }
        overlay.bodyContainer.addView(
            edit,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        overlay.addAction(context.getString(R.string.action_cancel), isPrimary = false) { onDismiss() }
        overlay.addAction(context.getString(R.string.action_save), isPrimary = true) {
            onConfirm(edit.text?.toString().orEmpty().trim())
        }
        edit.post { edit.requestFocus() }
        return overlay
    }
}
