package com.nuvio.tv.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.Dp

@Immutable
class NuvioFocusRingStyle internal constructor(
    val solidColor: Color,
    // [CUSTOM-HOOK: M17-POSTER-BORDER]
    val gradientColors: List<Color>
) {
    private val fullBrush = createThemeBrush(gradientColors)

    fun brush(alpha: Float = 1f): Brush {
        val normalizedAlpha = alpha.coerceIn(0f, 1f)
        if (normalizedAlpha == 1f) return fullBrush
        return createThemeBrush(gradientColors.map { color ->
            color.copy(alpha = color.alpha * normalizedAlpha)
        })
    }

    fun border(width: Dp, alpha: Float = 1f): BorderStroke {
        return BorderStroke(width, brush(alpha))
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is NuvioFocusRingStyle) return false
        return solidColor == other.solidColor && gradientColors == other.gradientColors
    }

    override fun hashCode(): Int {
        var result = solidColor.hashCode()
        result = 31 * result + gradientColors.hashCode()
        return result
    }
}

fun ThemeColorPalette.accentBrush(): Brush = createThemeBrush(accentGradient)

internal fun createThemeBrush(colors: List<Color>): Brush {
    return if (colors.size == 1) {
        SolidColor(colors.first())
    } else {
        Brush.linearGradient(colors)
    }
}

internal fun createFocusRingStyle(palette: ThemeColorPalette): NuvioFocusRingStyle {
    return NuvioFocusRingStyle(
        solidColor = palette.focusRing,
        gradientColors = palette.focusRingGradient
    )
}
