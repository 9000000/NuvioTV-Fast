package com.nuvio.tv.ui.dpad

import com.nuvio.tv.domain.model.AppTheme
import com.nuvio.tv.domain.model.CustomThemeColors
import com.nuvio.tv.domain.model.PosterBorderStyle
import com.nuvio.tv.ui.dpad.container.DpadGridRecyclerView
import com.nuvio.tv.ui.dpad.widgets.TvMarkdownFormatter
import com.nuvio.tv.ui.dpad.theme.NuvioNativePalettes
import com.nuvio.tv.ui.dpad.theme.NuvioNativePrimitives
import com.nuvio.tv.ui.dpad.theme.NuvioNativeThemeTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DpadPhase1CoreTest {

    @Test
    fun `native theme tokens resolve all themes and amoled pure black`() {
        for (theme in AppTheme.entries) {
            val tokens = NuvioNativeThemeTokens.create(
                context = null,
                appTheme = theme,
                amoledMode = true,
                amoledSurfacesMode = true,
                posterBorderStyle = PosterBorderStyle.PRISM
            )
            assertEquals(NuvioNativePrimitives.BLACK, tokens.background)
            assertEquals(NuvioNativePrimitives.BLACK, tokens.surface)
            val style = tokens.toDpadThemeStyle()
            assertTrue(style.isPrismBorder)
            assertFalse(style.hideFocusBorder)
        }
    }

    @Test
    fun `custom theme palette builds distinct focus ring and surfaces`() {
        val custom = CustomThemeColors(
            first = 0x102030,
            second = 0x38BDF8,
            third = 0x0EA5E9
        )
        val palette = NuvioNativePalettes.fromCustom(custom)
        assertEquals(0xFF38BDF8.toInt(), palette.secondary)
        assertEquals(3, palette.accentGradient.size)
        assertNotEquals(0, palette.background)
    }

    @Test
    fun `poster border style NONE hides focus border`() {
        val tokens = NuvioNativeThemeTokens.create(
            context = null,
            appTheme = AppTheme.OCEAN,
            posterBorderStyle = PosterBorderStyle.NONE
        )
        val style = tokens.toDpadThemeStyle()
        assertTrue(style.hideFocusBorder)
        assertTrue(style.focusGradientColors.isEmpty())
    }

    @Test
    fun `adaptive grid columns clamps cleanly`() {
        assertEquals(5, DpadGridRecyclerView.computeAdaptiveColumns(1000, 180, 20, minColumns = 2, maxColumns = 8))
        assertEquals(2, DpadGridRecyclerView.computeAdaptiveColumns(100, 180, 20, minColumns = 2, maxColumns = 8))
        assertEquals(8, DpadGridRecyclerView.computeAdaptiveColumns(5000, 180, 20, minColumns = 2, maxColumns = 8))
    }

    @Test
    fun `markdown formatter strips markers and preserves bullet and bold content`() {
        val formatted = TvMarkdownFormatter.toPlainText(
            "## Release 2.0\n- Added **DpadRecyclerView**\n- Fixed `focus` bug"
        )
        assertTrue(formatted.contains("Release 2.0"))
        assertTrue(formatted.contains("• Added DpadRecyclerView"))
        assertTrue(formatted.contains("• Fixed focus bug"))
        assertFalse(formatted.contains("**"))
        assertFalse(formatted.contains("`"))
    }
}
