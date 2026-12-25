package com.nuvio.tv.ui.screens.settings.nativeengine

import com.nuvio.tv.ui.screens.settings.SettingsCategory
import com.nuvio.tv.ui.screens.settings.SettingsNoteTone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FastSettingsEnginePolicyTest {

    @Test
    fun `buildFlatCollapsibleSettingsRows flattens children only when expanded`() {
        val collapsedHeader = FastSettingsRowItem.CollapsibleHeader(
            id = "sec_1",
            title = "Player",
            expanded = false,
            onToggle = {}
        )
        var childrenBuilt = false
        val collapsed = buildFlatCollapsibleSettingsRows(collapsedHeader) {
            childrenBuilt = true
            listOf(
                FastSettingsRowItem.Toggle(id = "t1", title = "T1", checked = true, onToggle = {})
            )
        }
        assertFalse("Children lambda must not execute when section is collapsed", childrenBuilt)
        assertEquals(listOf("sec_1"), collapsed.map { it.id })

        val expandedHeader = collapsedHeader.copy(expanded = true)
        val expanded = buildFlatCollapsibleSettingsRows(expandedHeader) {
            listOf(
                FastSettingsRowItem.Toggle(id = "t1", title = "T1", checked = true, onToggle = {}),
                FastSettingsRowItem.Action(id = "a1", title = "A1", onClick = {})
            )
        }
        assertEquals(listOf("sec_1", "t1", "a1"), expanded.map { it.id })
    }

    @Test
    fun `resolveFocusableSettingsRowIndex skips headers, notes, and disabled rows`() {
        val rows = listOf(
            FastSettingsRowItem.SectionHeader(id = "h0", title = "Section"),
            FastSettingsRowItem.Note(id = "n1", text = "Info", tone = SettingsNoteTone.Info),
            FastSettingsRowItem.Toggle(id = "t_disabled", title = "Disabled", checked = false, enabled = false, onToggle = {}),
            FastSettingsRowItem.Toggle(id = "t_ok", title = "Enabled", checked = true, enabled = true, onToggle = {}),
            FastSettingsRowItem.Action(id = "a_ok", title = "Action", onClick = {})
        )

        assertEquals(3, resolveFocusableSettingsRowIndex(rows, preferredId = null, fallbackIndex = 0))
        assertEquals(4, resolveFocusableSettingsRowIndex(rows, preferredId = "a_ok", fallbackIndex = 0))
        assertEquals(3, resolveFocusableSettingsRowIndex(rows, preferredId = "t_disabled", fallbackIndex = 0))
        assertEquals(3, resolveFocusableSettingsRowIndex(rows, preferredId = "missing", fallbackIndex = 1))
        assertEquals(-1, resolveFocusableSettingsRowIndex(emptyList()))
    }

    @Test
    fun `slider stepping helpers clamp cleanly to bounds`() {
        assertEquals(15, resolveNextSliderValue(current = 10, minValue = 0, maxValue = 100, step = 5, deltaSign = 1))
        assertEquals(100, resolveNextSliderValue(current = 98, minValue = 0, maxValue = 100, step = 5, deltaSign = 1))
        assertEquals(0, resolveNextSliderValue(current = 2, minValue = 0, maxValue = 100, step = 5, deltaSign = -1))

        val discrete = listOf(10, 25, 50, 100)
        assertEquals(25, resolveDiscreteSliderValue(discrete, current = 10, deltaSign = 1))
        assertEquals(10, resolveDiscreteSliderValue(discrete, current = 10, deltaSign = -1))
        assertEquals(100, resolveDiscreteSliderValue(discrete, current = 100, deltaSign = 1))
        assertEquals(50, resolveDiscreteSliderValue(discrete, current = 100, deltaSign = -1))
    }

    @Test
    fun `fastSettingsRowVisualsEqual detects toggle and slider value changes accurately`() {
        val t1 = FastSettingsRowItem.Toggle(id = "t", title = "AMOLED", checked = false, onToggle = {})
        val t2 = t1.copy(checked = true)
        val t3 = FastSettingsRowItem.Toggle(id = "t", title = "AMOLED", checked = false, onToggle = {})
        assertTrue(fastSettingsRowVisualsEqual(t1, t3))
        assertFalse(fastSettingsRowVisualsEqual(t1, t2))

        val s1 = FastSettingsRowItem.Slider(
            id = "s", title = "Buffer", valueText = "50 MB", progressFraction = 0.5f,
            onDecrease = {}, onIncrease = {}
        )
        val s2 = s1.copy(valueText = "60 MB", progressFraction = 0.6f)
        assertFalse(fastSettingsRowVisualsEqual(s1, s2))
    }

    @Test
    fun `every settings category resolves to a non-empty native icon kind`() {
        for (cat in SettingsCategory.entries) {
            assertNotEquals(FastSettingsIconKind.NONE, categoryIconKind(cat))
        }
    }

    @Test
    fun `native settings engine wiring and dialog upgrade regression guards hold`() {
        val root = listOf(java.io.File("src/main/java"), java.io.File("app/src/main/java")).first { it.isDirectory }
        val settingsScreen = java.io.File(root, "com/nuvio/tv/ui/screens/settings/SettingsScreen.kt").readText()
        val designSystem = java.io.File(root, "com/nuvio/tv/ui/screens/settings/SettingsDesignSystem.kt").readText()
        val detailGrid = java.io.File(root, "com/nuvio/tv/ui/screens/settings/nativeengine/FastSettingsDetailGridView.kt").readText()
        val scrollIndicators = java.io.File(root, "com/nuvio/tv/ui/screens/settings/SettingsScrollIndicators.kt").readText()

        assertTrue(settingsScreen.contains("FastSettingsScreen("))
        assertTrue(designSystem.contains("FastSettingsNativeChoiceList("))
        assertTrue(designSystem.contains(".drawBehind {"))
        assertTrue(detailGrid.contains("setSmoothScrollSpeedFactor("))
        assertTrue(detailGrid.contains("override fun clearChildFocus(child: View?)"))
        assertTrue(scrollIndicators.contains("derivedStateOf"))
    }
}
