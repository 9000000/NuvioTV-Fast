package com.nuvio.tv.ui.screens.settings.nativeengine

import androidx.annotation.RawRes
import androidx.compose.runtime.Composable
import com.nuvio.tv.ui.leanback.pool.LeanbackPoolManager
import com.nuvio.tv.ui.screens.settings.SettingsCategory
import com.nuvio.tv.ui.screens.settings.SettingsNoteTone

internal enum class FastSettingsTrailingKind {
    CHEVRON,
    EXTERNAL,
    NONE
}

internal enum class FastSettingsIconKind {
    NONE,
    PERSON,
    PEOPLE,
    GROUPS,
    PALETTE,
    GRID,
    EXPLORE,
    PLAY,
    LINK,
    EXTENSION,
    SYNC,
    BUILD,
    INFO,
    BUG,
    TUNE,
    CLOUD_DOWNLOAD,
    DNS,
    FAST_FORWARD,
    FOLDER,
    POWER,
    REORDER,
    DISPLAY,
    PLAYLIST,
    QUEUE_NEXT,
    LAYERS,
    VOLUME,
    SUBTITLES,
    VIDEO,
    NETWORK,
    HUB,
    DASHBOARD,
    AGENDA,
    SIDEBAR,
    HISTORY,
    FOCUS,
    ROUNDED,
    DEPTH,
    PHOTO,
    DESCRIPTION,
    LIST,
    RESET,
    SETTINGS
}

internal data class FastSettingsChoiceChip(
    val id: String,
    val label: String,
    val swatchColorArgb: Int? = null,
    val swatchSecondaryArgb: Int? = null
)

internal data class FastSettingsRailEntry(
    val category: SettingsCategory,
    val title: String,
    val icon: FastSettingsIconKind = FastSettingsIconKind.SETTINGS,
    @param:RawRes val rawIconRes: Int? = null,
    val startsNewGroup: Boolean = false
)

/**
 * Pure declarative row specification consumed by [FastSettingsDetailAdapter].
 *
 * Every item has a stable [id] for O(N) `DiffUtil` matching and supports in-place payload
 * updates for toggles, values, and sliders without recreating views or dropping D-pad focus.
 */
internal sealed interface FastSettingsRowItem {
    val id: String
    val viewType: Int
    val isFocusableRow: Boolean

    data class SectionHeader(
        override val id: String,
        val title: String,
        val description: String? = null
    ) : FastSettingsRowItem {
        override val viewType: Int get() = LeanbackPoolManager.VIEW_TYPE_SETTINGS_SECTION_HEADER
        override val isFocusableRow: Boolean get() = false
    }

    data class CollapsibleHeader(
        override val id: String,
        val title: String,
        val subtitle: String? = null,
        val value: String? = null,
        val icon: FastSettingsIconKind = FastSettingsIconKind.NONE,
        val expanded: Boolean = false,
        val onToggle: () -> Unit
    ) : FastSettingsRowItem {
        override val viewType: Int get() = LeanbackPoolManager.VIEW_TYPE_SETTINGS_COLLAPSIBLE
        override val isFocusableRow: Boolean get() = true
    }

    data class Toggle(
        override val id: String,
        val title: String,
        val subtitle: String? = null,
        val checked: Boolean,
        val enabled: Boolean = true,
        val indentLevel: Int = 0,
        val onToggle: () -> Unit
    ) : FastSettingsRowItem {
        override val viewType: Int get() = LeanbackPoolManager.VIEW_TYPE_SETTINGS_TOGGLE
        override val isFocusableRow: Boolean get() = enabled
    }

    data class Action(
        override val id: String,
        val title: String,
        val subtitle: String? = null,
        val value: String? = null,
        val valueColorArgb: Int? = null,
        val icon: FastSettingsIconKind = FastSettingsIconKind.NONE,
        @param:RawRes val rawIconRes: Int? = null,
        val trailingKind: FastSettingsTrailingKind = FastSettingsTrailingKind.CHEVRON,
        val enabled: Boolean = true,
        val indentLevel: Int = 0,
        val onClick: () -> Unit
    ) : FastSettingsRowItem {
        override val viewType: Int get() = LeanbackPoolManager.VIEW_TYPE_SETTINGS_ACTION
        override val isFocusableRow: Boolean get() = enabled
    }

    data class Slider(
        override val id: String,
        val title: String,
        val subtitle: String? = null,
        val valueText: String,
        val progressFraction: Float,
        val enabled: Boolean = true,
        val indentLevel: Int = 0,
        val onDecrease: () -> Unit,
        val onIncrease: () -> Unit
    ) : FastSettingsRowItem {
        override val viewType: Int get() = LeanbackPoolManager.VIEW_TYPE_SETTINGS_SLIDER
        override val isFocusableRow: Boolean get() = enabled
    }

    data class ChoiceStrip(
        override val id: String,
        val title: String,
        val subtitle: String? = null,
        val chips: List<FastSettingsChoiceChip>,
        val selectedId: String,
        val enabled: Boolean = true,
        val indentLevel: Int = 0,
        val onSelect: (String) -> Unit
    ) : FastSettingsRowItem {
        override val viewType: Int get() = LeanbackPoolManager.VIEW_TYPE_SETTINGS_CHOICE_STRIP
        override val isFocusableRow: Boolean get() = enabled && chips.isNotEmpty()
    }

    data class Note(
        override val id: String,
        val text: String,
        val tone: SettingsNoteTone = SettingsNoteTone.Info,
        val indentLevel: Int = 0
    ) : FastSettingsRowItem {
        override val viewType: Int get() = LeanbackPoolManager.VIEW_TYPE_SETTINGS_NOTE
        override val isFocusableRow: Boolean get() = false
    }

    data class ButtonRow(
        override val id: String,
        val text: String,
        val icon: FastSettingsIconKind = FastSettingsIconKind.RESET,
        val enabled: Boolean = true,
        val indentLevel: Int = 0,
        val onClick: () -> Unit
    ) : FastSettingsRowItem {
        override val viewType: Int get() = LeanbackPoolManager.VIEW_TYPE_SETTINGS_BUTTON
        override val isFocusableRow: Boolean get() = enabled
    }

    data class ComposeSlot(
        override val id: String,
        val contentKey: Any,
        val fillViewport: Boolean = false,
        val content: @Composable () -> Unit
    ) : FastSettingsRowItem {
        override val viewType: Int get() = LeanbackPoolManager.VIEW_TYPE_SETTINGS_COMPOSE_SLOT
        override val isFocusableRow: Boolean get() = true
    }
}

internal data class FastSettingsOptionItem(
    val id: String,
    val title: String,
    val description: String? = null,
    val trailing: String? = null,
    val warning: String? = null,
    val isSelected: Boolean = false
)

internal fun fastSettingsRowVisualsEqual(old: FastSettingsRowItem, new: FastSettingsRowItem): Boolean {
    if (old === new) return true
    if (old.id != new.id || old.viewType != new.viewType) return false
    return when {
        old is FastSettingsRowItem.SectionHeader && new is FastSettingsRowItem.SectionHeader ->
            old.title == new.title && old.description == new.description
        old is FastSettingsRowItem.CollapsibleHeader && new is FastSettingsRowItem.CollapsibleHeader ->
            old.title == new.title &&
                old.subtitle == new.subtitle &&
                old.value == new.value &&
                old.icon == new.icon &&
                old.expanded == new.expanded
        old is FastSettingsRowItem.Toggle && new is FastSettingsRowItem.Toggle ->
            old.title == new.title &&
                old.subtitle == new.subtitle &&
                old.checked == new.checked &&
                old.enabled == new.enabled &&
                old.indentLevel == new.indentLevel
        old is FastSettingsRowItem.Action && new is FastSettingsRowItem.Action ->
            old.title == new.title &&
                old.subtitle == new.subtitle &&
                old.value == new.value &&
                old.valueColorArgb == new.valueColorArgb &&
                old.icon == new.icon &&
                old.rawIconRes == new.rawIconRes &&
                old.trailingKind == new.trailingKind &&
                old.enabled == new.enabled &&
                old.indentLevel == new.indentLevel
        old is FastSettingsRowItem.Slider && new is FastSettingsRowItem.Slider ->
            old.title == new.title &&
                old.subtitle == new.subtitle &&
                old.valueText == new.valueText &&
                old.progressFraction == new.progressFraction &&
                old.enabled == new.enabled &&
                old.indentLevel == new.indentLevel
        old is FastSettingsRowItem.ChoiceStrip && new is FastSettingsRowItem.ChoiceStrip ->
            old.title == new.title &&
                old.subtitle == new.subtitle &&
                old.chips == new.chips &&
                old.selectedId == new.selectedId &&
                old.enabled == new.enabled &&
                old.indentLevel == new.indentLevel
        old is FastSettingsRowItem.Note && new is FastSettingsRowItem.Note ->
            old.text == new.text && old.tone == new.tone && old.indentLevel == new.indentLevel
        old is FastSettingsRowItem.ButtonRow && new is FastSettingsRowItem.ButtonRow ->
            old.text == new.text &&
                old.icon == new.icon &&
                old.enabled == new.enabled &&
                old.indentLevel == new.indentLevel
        old is FastSettingsRowItem.ComposeSlot && new is FastSettingsRowItem.ComposeSlot ->
            old.contentKey == new.contentKey && old.fillViewport == new.fillViewport
        else -> false
    }
}

internal fun resolveFocusableSettingsRowIndex(
    items: List<FastSettingsRowItem>,
    preferredId: String? = null,
    fallbackIndex: Int = 0
): Int {
    if (items.isEmpty()) return -1
    if (!preferredId.isNullOrBlank()) {
        val exact = items.indexOfFirst { it.id == preferredId && it.isFocusableRow }
        if (exact >= 0) return exact
    }
    val clamped = fallbackIndex.coerceIn(0, items.lastIndex)
    for (i in clamped..items.lastIndex) {
        if (items[i].isFocusableRow) return i
    }
    for (i in (clamped - 1) downTo 0) {
        if (items[i].isFocusableRow) return i
    }
    return -1
}

internal fun resolveNextSliderValue(
    current: Int,
    minValue: Int,
    maxValue: Int,
    step: Int,
    deltaSign: Int
): Int {
    val safeStep = step.coerceAtLeast(1)
    return when {
        deltaSign > 0 -> (current + safeStep).coerceAtMost(maxValue)
        deltaSign < 0 -> (current - safeStep).coerceAtLeast(minValue)
        else -> current.coerceIn(minValue, maxValue)
    }
}

internal fun resolveDiscreteSliderValue(
    values: List<Int>,
    current: Int,
    deltaSign: Int
): Int {
    if (values.isEmpty()) return current
    val idx = values.indexOf(current).let { if (it >= 0) it else 0 }
    val nextIdx = (idx + deltaSign.coerceIn(-1, 1)).coerceIn(0, values.lastIndex)
    return values[nextIdx]
}

internal inline fun buildFlatCollapsibleSettingsRows(
    sectionHeader: FastSettingsRowItem.CollapsibleHeader,
    children: () -> List<FastSettingsRowItem>
): List<FastSettingsRowItem> {
    if (!sectionHeader.expanded) return listOf(sectionHeader)
    val childItems = children()
    return ArrayList<FastSettingsRowItem>(1 + childItems.size).apply {
        add(sectionHeader)
        addAll(childItems)
    }
}

internal fun categoryIconKind(category: SettingsCategory): FastSettingsIconKind = when (category) {
    SettingsCategory.ACCOUNT -> FastSettingsIconKind.PERSON
    SettingsCategory.PROFILES -> FastSettingsIconKind.PEOPLE
    SettingsCategory.WATCH_PARTY -> FastSettingsIconKind.GROUPS
    SettingsCategory.APPEARANCE -> FastSettingsIconKind.PALETTE
    SettingsCategory.LAYOUT -> FastSettingsIconKind.GRID
    SettingsCategory.CONTENT_DISCOVERY -> FastSettingsIconKind.EXPLORE
    SettingsCategory.PLAYBACK -> FastSettingsIconKind.PLAY
    SettingsCategory.INTEGRATION -> FastSettingsIconKind.LINK
    SettingsCategory.EXTENSIONS -> FastSettingsIconKind.EXTENSION
    SettingsCategory.TRACKING -> FastSettingsIconKind.SYNC
    SettingsCategory.ADVANCED -> FastSettingsIconKind.BUILD
    SettingsCategory.ABOUT -> FastSettingsIconKind.INFO
    SettingsCategory.DEBUG -> FastSettingsIconKind.BUG
    SettingsCategory.EXPERIENCE -> FastSettingsIconKind.TUNE
}
