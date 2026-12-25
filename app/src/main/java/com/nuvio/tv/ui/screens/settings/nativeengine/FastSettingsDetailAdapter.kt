package com.nuvio.tv.ui.screens.settings.nativeengine

import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import com.nuvio.tv.ui.leanback.pool.LeanbackPoolManager

/**
 * High-performance `RecyclerView.Adapter` for the Native Settings Detail Pane.
 *
 * Uses O(N) `DiffUtil` with in-place payload updates so toggling a switch, nudging a slider,
 * or expanding/collapsing a section never recreates ViewHolders or disrupts D-pad focus.
 */
internal class FastSettingsDetailAdapter(
    private var theme: FastSettingsThemeStyle,
    private val onRowFocused: (String) -> Unit
) : RecyclerView.Adapter<FastSettingsBaseViewHolder>() {

    private var items: List<FastSettingsRowItem> = emptyList()
    private val attachedHolders = LinkedHashSet<FastSettingsBaseViewHolder>()

    fun currentItems(): List<FastSettingsRowItem> = items

    fun indexOfId(id: String): Int = items.indexOfFirst { it.id == id }

    override fun getItemCount(): Int = items.size

    override fun getItemViewType(position: Int): Int = items[position].viewType

    fun submitItems(newItems: List<FastSettingsRowItem>, resetList: Boolean = false) {
        val oldItems = items
        if (!resetList && oldItems === newItems) return
        items = newItems
        if (resetList || oldItems.isEmpty() || newItems.isEmpty()) {
            notifyDataSetChanged()
            return
        }
        val diff = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize(): Int = oldItems.size
            override fun getNewListSize(): Int = newItems.size

            override fun areItemsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean {
                val o = oldItems[oldItemPosition]
                val n = newItems[newItemPosition]
                return o.id == n.id && o.viewType == n.viewType
            }

            override fun areContentsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean =
                fastSettingsRowVisualsEqual(oldItems[oldItemPosition], newItems[newItemPosition])

            override fun getChangePayload(oldItemPosition: Int, newItemPosition: Int): Any = PAYLOAD_IN_PLACE
        }, false)
        diff.dispatchUpdatesTo(this)
    }

    fun updateTheme(newTheme: FastSettingsThemeStyle) {
        if (theme == newTheme) return
        theme = newTheme
        for (holder in attachedHolders) {
            holder.applyTheme(newTheme)
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): FastSettingsBaseViewHolder {
        return when (viewType) {
            LeanbackPoolManager.VIEW_TYPE_SETTINGS_SECTION_HEADER ->
                SectionHeaderViewHolder.create(parent)
            LeanbackPoolManager.VIEW_TYPE_SETTINGS_COLLAPSIBLE,
            LeanbackPoolManager.VIEW_TYPE_SETTINGS_ACTION ->
                ActionOrCollapsibleViewHolder.create(parent, onRowFocused)
            LeanbackPoolManager.VIEW_TYPE_SETTINGS_TOGGLE ->
                ToggleRowViewHolder.create(parent, onRowFocused)
            LeanbackPoolManager.VIEW_TYPE_SETTINGS_SLIDER ->
                SliderRowViewHolder.create(parent, onRowFocused)
            LeanbackPoolManager.VIEW_TYPE_SETTINGS_CHOICE_STRIP ->
                ChoiceStripRowViewHolder.create(parent, onRowFocused)
            LeanbackPoolManager.VIEW_TYPE_SETTINGS_NOTE ->
                NoteRowViewHolder.create(parent)
            LeanbackPoolManager.VIEW_TYPE_SETTINGS_BUTTON ->
                ButtonRowViewHolder.create(parent, onRowFocused)
            LeanbackPoolManager.VIEW_TYPE_SETTINGS_COMPOSE_SLOT ->
                ComposeSlotViewHolder.create(parent)
            else -> ActionOrCollapsibleViewHolder.create(parent, onRowFocused)
        }
    }

    override fun onBindViewHolder(holder: FastSettingsBaseViewHolder, position: Int) {
        when (val item = items[position]) {
            is FastSettingsRowItem.SectionHeader -> (holder as SectionHeaderViewHolder).bind(item, theme)
            is FastSettingsRowItem.CollapsibleHeader -> (holder as ActionOrCollapsibleViewHolder).bindCollapsible(item, theme)
            is FastSettingsRowItem.Toggle -> (holder as ToggleRowViewHolder).bind(item, theme)
            is FastSettingsRowItem.Action -> (holder as ActionOrCollapsibleViewHolder).bindAction(item, theme)
            is FastSettingsRowItem.Slider -> (holder as SliderRowViewHolder).bind(item, theme)
            is FastSettingsRowItem.ChoiceStrip -> (holder as ChoiceStripRowViewHolder).bind(item, theme)
            is FastSettingsRowItem.Note -> (holder as NoteRowViewHolder).bind(item, theme)
            is FastSettingsRowItem.ButtonRow -> (holder as ButtonRowViewHolder).bind(item, theme)
            is FastSettingsRowItem.ComposeSlot -> (holder as ComposeSlotViewHolder).bind(item)
        }
    }

    override fun onBindViewHolder(
        holder: FastSettingsBaseViewHolder,
        position: Int,
        payloads: MutableList<Any>
    ) {
        if (payloads.isEmpty()) {
            onBindViewHolder(holder, position)
            return
        }
        when (val item = items[position]) {
            is FastSettingsRowItem.Toggle -> (holder as ToggleRowViewHolder).bindPayload(item, theme)
            else -> onBindViewHolder(holder, position)
        }
    }

    override fun onViewAttachedToWindow(holder: FastSettingsBaseViewHolder) {
        super.onViewAttachedToWindow(holder)
        attachedHolders.add(holder)
    }

    override fun onViewDetachedFromWindow(holder: FastSettingsBaseViewHolder) {
        attachedHolders.remove(holder)
        super.onViewDetachedFromWindow(holder)
    }

    override fun onViewRecycled(holder: FastSettingsBaseViewHolder) {
        attachedHolders.remove(holder)
        holder.boundId = null
        super.onViewRecycled(holder)
    }

    private companion object {
        const val PAYLOAD_IN_PLACE = "in_place"
    }
}
