package com.nuvio.tv.ui.screens.settings.nativeengine

import android.content.Context
import android.os.SystemClock
import android.util.AttributeSet
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import androidx.leanback.widget.BaseGridView
import androidx.leanback.widget.VerticalGridView
import androidx.recyclerview.widget.RecyclerView

private const val SETTINGS_VERTICAL_REPEAT_INTERVAL_MS = 95L
private const val SETTINGS_VERTICAL_HOLD_SCROLL_DURATION_MS = 125
private const val SETTINGS_STEP_SPEED_FACTOR = 2.6f
private const val SETTINGS_HOLD_SPEED_FACTOR = 1.65f
private val SETTINGS_HOLD_INTERPOLATOR = LinearInterpolator()

/**
 * Persistent native Leanback [VerticalGridView] powering the right/main Settings Detail Pane.
 *
 * Incorporates verified D-pad ergonomics:
 * - Symmetric UP == DOWN scroll pacing (`setSmoothScrollSpeedFactor` step/hold parity).
 * - Focus protection during vertical hold (`clearChildFocus` guard).
 * - Clean native return-to-rail handoff on `DPAD_LEFT` (Classic/Zen) or top `DPAD_UP` (Horizon),
 *   respecting active `Slider` and `ChoiceStrip` horizontal controls.
 */
internal class FastSettingsDetailGridView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : VerticalGridView(context, attrs, defStyleAttr) {

    var isHorizonTopBarMode: Boolean = false
    var animationsEnabled: Boolean = true
    var onNavigateToRail: (() -> Boolean)? = null
    var onBackPressedInDetail: (() -> Boolean)? = null

    private var isHoldingVertical: Boolean = false
    private var lastRepeatAtMs: Long = 0L

    private val detailAdapter: FastSettingsDetailAdapter?
        get() = adapter as? FastSettingsDetailAdapter

    init {
        setNumColumns(1)
        focusScrollStrategy = BaseGridView.FOCUS_SCROLL_ALIGNED
        windowAlignment = BaseGridView.WINDOW_ALIGN_BOTH_EDGE
        windowAlignmentOffset = context.dpToPx(64f)
        windowAlignmentOffsetPercent = BaseGridView.WINDOW_ALIGN_OFFSET_PERCENT_DISABLED
        itemAlignmentOffset = 0
        itemAlignmentOffsetPercent = 0f
        clipToPadding = false
        clipChildren = false
        descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        itemAnimator = null
        layoutManager?.isItemPrefetchEnabled = true
        setItemViewCacheSize(4)
        setSmoothScrollSpeedFactor(SETTINGS_STEP_SPEED_FACTOR)
    }

    override fun smoothScrollBy(dx: Int, dy: Int) {
        if (isHoldingVertical && dy != 0 && dx == 0) {
            super.smoothScrollBy(dx, dy, SETTINGS_HOLD_INTERPOLATOR, SETTINGS_VERTICAL_HOLD_SCROLL_DURATION_MS)
        } else {
            super.smoothScrollBy(dx, dy)
        }
    }

    override fun clearChildFocus(child: View?) {
        if (isHoldingVertical && isAttachedToWindow) {
            return
        }
        super.clearChildFocus(child)
    }

    fun focusItemById(preferredId: String? = null, fallbackIndex: Int = 0): Boolean {
        val adapterRef = detailAdapter ?: return false
        val items = adapterRef.currentItems()
        val targetIdx = resolveFocusableSettingsRowIndex(items, preferredId, fallbackIndex)
        if (targetIdx !in items.indices) return false

        descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        setSelectedPosition(targetIdx)
        val vh = findViewHolderForAdapterPosition(targetIdx)
        if (vh != null) {
            return focusHolder(vh)
        }
        post {
            if (!isAttachedToWindow) return@post
            val deferredVh = findViewHolderForAdapterPosition(targetIdx)
            if (deferredVh != null) {
                focusHolder(deferredVh)
            } else {
                requestFocus()
            }
        }
        return true
    }

    private fun focusHolder(vh: RecyclerView.ViewHolder): Boolean {
        return when (vh) {
            is ChoiceStripRowViewHolder -> vh.focusSelectedChip()
            is ButtonRowViewHolder -> vh.buttonBox.requestFocus()
            else -> vh.itemView.requestFocus()
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent?): Boolean {
        if (event == null) return false

        if (event.action == KeyEvent.ACTION_UP) {
            if (event.keyCode == KeyEvent.KEYCODE_DPAD_UP || event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                if (isHoldingVertical) {
                    isHoldingVertical = false
                    setSmoothScrollSpeedFactor(SETTINGS_STEP_SPEED_FACTOR)
                }
            }
            return super.dispatchKeyEvent(event)
        }

        if (event.action == KeyEvent.ACTION_DOWN) {
            val isRtl = layoutDirection == LAYOUT_DIRECTION_RTL
            val toRailKey = if (isRtl) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
            val focusedChild = findFocus()
            val focusedHolder = if (focusedChild != null) findContainingViewHolder(focusedChild) else null

            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                    if (event.repeatCount > 0) {
                        val now = SystemClock.uptimeMillis()
                        if (!isHoldingVertical) {
                            isHoldingVertical = true
                            setSmoothScrollSpeedFactor(SETTINGS_HOLD_SPEED_FACTOR)
                        }
                        if (now - lastRepeatAtMs < SETTINGS_VERTICAL_REPEAT_INTERVAL_MS) {
                            return true
                        }
                        lastRepeatAtMs = now
                    } else {
                        isHoldingVertical = false
                        setSmoothScrollSpeedFactor(SETTINGS_STEP_SPEED_FACTOR)
                        lastRepeatAtMs = SystemClock.uptimeMillis()
                    }

                    // In Horizon mode, pressing UP on the first focusable item returns to the Top Bar.
                    if (isHorizonTopBarMode && event.keyCode == KeyEvent.KEYCODE_DPAD_UP) {
                        val items = detailAdapter?.currentItems().orEmpty()
                        val firstFocusable = resolveFocusableSettingsRowIndex(items, preferredId = null, fallbackIndex = 0)
                        val curPos = focusedHolder?.bindingAdapterPosition ?: selectedPosition
                        if (firstFocusable >= 0 && curPos <= firstFocusable) {
                            if (onNavigateToRail?.invoke() == true) return true
                        }
                    }
                }
                toRailKey -> {
                    if (!isHorizonTopBarMode) {
                        // Sliders consume LEFT/RIGHT for value adjustment.
                        if (focusedHolder is SliderRowViewHolder) {
                            return super.dispatchKeyEvent(event)
                        }
                        // ChoiceStrip only hands back to Rail when already on the first chip.
                        if (focusedHolder is ChoiceStripRowViewHolder && !focusedHolder.isFirstChipFocused()) {
                            return super.dispatchKeyEvent(event)
                        }
                        // ComposeSlot may handle its own internal horizontal controls; let it try first.
                        if (focusedHolder is ComposeSlotViewHolder) {
                            if (super.dispatchKeyEvent(event)) return true
                        }
                        if (onNavigateToRail?.invoke() == true) {
                            return true
                        }
                    }
                }
                KeyEvent.KEYCODE_BACK -> {
                    if (event.repeatCount == 0 && onBackPressedInDetail?.invoke() == true) {
                        return true
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onDetachedFromWindow() {
        isHoldingVertical = false
        setSmoothScrollSpeedFactor(SETTINGS_STEP_SPEED_FACTOR)
        super.onDetachedFromWindow()
    }
}
