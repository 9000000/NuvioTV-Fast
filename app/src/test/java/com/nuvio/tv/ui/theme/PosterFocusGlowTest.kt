package com.nuvio.tv.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Glow
import com.nuvio.tv.domain.model.PosterBorderStyle
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalTvMaterial3Api::class)
class PosterFocusGlowTest {

    @Test
    fun `unfocused, disabled, or NONE style always yields Glow None`() {
        val whiteRing = createPosterFocusRingStyle(PosterBorderStyle.SOLID_WHITE, ThemeColors.Ocean)
        val noneRing = createPosterFocusRingStyle(PosterBorderStyle.NONE, ThemeColors.Ocean)

        assertEquals(
            Glow.None,
            resolvePosterFocusGlow(PosterBorderStyle.SOLID_WHITE, whiteRing, null, isFocused = false)
        )
        assertEquals(
            Glow.None,
            resolvePosterFocusGlow(PosterBorderStyle.SOLID_WHITE, whiteRing, null, isFocused = true, enabled = false)
        )
        assertEquals(
            Glow.None,
            resolvePosterFocusGlow(PosterBorderStyle.NONE, noneRing, 0xFF11AAFF.toInt(), isFocused = true)
        )
    }

    @Test
    fun `solid border styles harmonize glow color with the chosen solid border`() {
        val goldRing = createPosterFocusRingStyle(PosterBorderStyle.SOLID_GOLD, ThemeColors.Ocean)
        val glow = resolvePosterFocusGlow(
            borderStyle = PosterBorderStyle.SOLID_GOLD,
            focusRingStyle = goldRing,
            dominantColorArgb = 0xFF00AAFF.toInt(),
            isFocused = true,
            elevation = 18.dp
        )

        assertEquals(Color(0xFFFFD000), glow.elevationColor)
        assertEquals(18.dp, glow.elevation)
    }

    @Test
    fun `POSTER_COLOR uses extracted focus ring color`() {
        val dynamicColor = Color(0xFFE040FB)
        val dynamicRing = NuvioFocusRingStyle(dynamicColor, listOf(dynamicColor))
        val glow = resolvePosterFocusGlow(
            borderStyle = PosterBorderStyle.POSTER_COLOR,
            focusRingStyle = dynamicRing,
            dominantColorArgb = null,
            isFocused = true,
            elevation = 18.dp
        )

        assertEquals(dynamicColor, glow.elevationColor)
        assertEquals(18.dp, glow.elevation)
    }

    @Test
    fun `THEME and RAINBOW use dominant artwork color when valid and fall back cleanly`() {
        val themeRing = createPosterFocusRingStyle(PosterBorderStyle.THEME, ThemeColors.Ocean)
        val sampledArgb = 0xFF22C55E.toInt()
        val sampledGlow = resolvePosterFocusGlow(
            borderStyle = PosterBorderStyle.THEME,
            focusRingStyle = themeRing,
            dominantColorArgb = sampledArgb,
            isFocused = true,
            elevation = 16.dp
        )
        assertEquals(Color(sampledArgb), sampledGlow.elevationColor)

        val fallbackThemeGlow = resolvePosterFocusGlow(
            borderStyle = PosterBorderStyle.THEME,
            focusRingStyle = themeRing,
            dominantColorArgb = null,
            isFocused = true,
            elevation = 16.dp
        )
        assertEquals(themeRing.solidColor, fallbackThemeGlow.elevationColor)

        val fallbackRainbow = Color(0xFFF59E0B)
        val rainbowGlow = resolvePosterFocusGlow(
            borderStyle = PosterBorderStyle.RAINBOW,
            focusRingStyle = PosterFocusRingStyle,
            dominantColorArgb = null,
            isFocused = true,
            elevation = 16.dp,
            fallbackColor = fallbackRainbow
        )
        assertEquals(fallbackRainbow, rainbowGlow.elevationColor)
    }

    @Test
    fun `PRISM uses non-transparent sentinel ring and yields Glow None`() {
        val prismRing = createPosterFocusRingStyle(PosterBorderStyle.PRISM, ThemeColors.Ocean)
        assertEquals(PosterPrismFocusRingStyle, prismRing)
        assertEquals(
            Glow.None,
            resolvePosterFocusGlow(
                borderStyle = PosterBorderStyle.PRISM,
                focusRingStyle = prismRing,
                dominantColorArgb = 0xFF22C55E.toInt(),
                isFocused = true,
                elevation = 18.dp
            )
        )
        assertEquals(PosterBorderStyle.POSTER_COLOR, PosterBorderStyle.Default)
    }
}
