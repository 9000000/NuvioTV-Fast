package com.nuvio.tv.ui.dpad.theme

import com.nuvio.tv.domain.model.AppTheme
import com.nuvio.tv.domain.model.CustomThemeColors
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Pure Android ARGB color palette for every [AppTheme] (zero Jetpack Compose dependency).
 */
data class NuvioNativePalette(
    val secondary: Int,
    val secondaryVariant: Int,
    val onSecondary: Int = NuvioNativePrimitives.WHITE,
    val onSecondaryVariant: Int = NuvioNativePrimitives.WHITE,
    val accentGradient: List<Int> = listOf(secondary),
    val focusRing: Int,
    val focusRingGradient: List<Int> = listOf(focusRing),
    val focusBackground: Int,
    val background: Int = NuvioNativePrimitives.NEUTRAL_950,
    val backgroundElevated: Int = NuvioNativePrimitives.NEUTRAL_900,
    val backgroundCard: Int = NuvioNativePrimitives.NEUTRAL_825,
    val surface: Int = NuvioNativePrimitives.NEUTRAL_875,
    val surfaceVariant: Int = NuvioNativePrimitives.NEUTRAL_800,
    val panel: Int = NuvioNativePrimitives.NEUTRAL_900,
    val overlay: Int = 0xD9000000.toInt(),
    val field: Int = NuvioNativePrimitives.NEUTRAL_850,
    val menu: Int = NuvioNativePrimitives.NEUTRAL_875,
    val modal: Int = NuvioNativePrimitives.NEUTRAL_900,
    val playerOverlay: Int = 0xCC000000.toInt()
)

object NuvioNativePalettes {
    private val goldGradient = listOf(
        0xFF8A5700.toInt(),
        0xFFE8A91C.toInt(),
        0xFFFFF1A8.toInt(),
        0xFFFFD45C.toInt(),
        0xFF9A6200.toInt()
    )
    private val jadeGradient = listOf(
        0xFF7BF08D.toInt(),
        0xFF22D37C.toInt(),
        0xFF0BBF9A.toInt()
    )
    private val roseGoldGradient = listOf(
        0xFFB75AFF.toInt(),
        0xFFEC70A9.toInt(),
        0xFFFFB37A.toInt()
    )
    private val arcticBlueGradient = listOf(
        0xFF4DE3FF.toInt(),
        0xFF3185F5.toInt(),
        0xFF4D55E8.toInt()
    )
    private val graphiteGradient = listOf(
        0xFFF3F5F7.toInt(),
        0xFFAAB2BE.toInt(),
        0xFF687381.toInt()
    )

    val Crimson = NuvioNativePalette(
        secondary = NuvioNativePrimitives.RED_500,
        secondaryVariant = NuvioNativePrimitives.RED_600,
        focusRing = NuvioNativePrimitives.RED_300,
        focusBackground = 0xFF3D1A1A.toInt(),
        backgroundCard = 0xFF241A1A.toInt()
    )

    val Ocean = NuvioNativePalette(
        secondary = NuvioNativePrimitives.BLUE_500,
        secondaryVariant = NuvioNativePrimitives.BLUE_700,
        focusRing = NuvioNativePrimitives.BLUE_300,
        focusBackground = 0xFF1A2D3D.toInt(),
        background = 0xFF0D0D0F.toInt(),
        backgroundElevated = 0xFF1A1A1E.toInt(),
        backgroundCard = 0xFF1A1F24.toInt()
    )

    val Violet = NuvioNativePalette(
        secondary = NuvioNativePrimitives.VIOLET_500,
        secondaryVariant = NuvioNativePrimitives.VIOLET_700,
        focusRing = NuvioNativePrimitives.VIOLET_300,
        focusBackground = 0xFF2D1A3D.toInt(),
        background = 0xFF0D0D0F.toInt(),
        backgroundElevated = 0xFF1A1A1E.toInt(),
        backgroundCard = 0xFF1F1A24.toInt()
    )

    val Emerald = NuvioNativePalette(
        secondary = NuvioNativePrimitives.GREEN_500,
        secondaryVariant = NuvioNativePrimitives.GREEN_700,
        focusRing = NuvioNativePrimitives.GREEN_300,
        focusBackground = 0xFF1A3D1E.toInt(),
        backgroundCard = 0xFF1A241A.toInt()
    )

    val Amber = NuvioNativePalette(
        secondary = NuvioNativePrimitives.AMBER_500,
        secondaryVariant = NuvioNativePrimitives.AMBER_700,
        focusRing = NuvioNativePrimitives.AMBER_300,
        focusBackground = 0xFF3D2D1A.toInt(),
        background = 0xFF0F0D0D.toInt(),
        backgroundElevated = 0xFF1E1A1A.toInt(),
        backgroundCard = 0xFF24201A.toInt()
    )

    val Rose = NuvioNativePalette(
        secondary = NuvioNativePrimitives.ROSE_500,
        secondaryVariant = NuvioNativePrimitives.ROSE_700,
        focusRing = NuvioNativePrimitives.ROSE_300,
        focusBackground = 0xFF3D1A2D.toInt(),
        backgroundCard = 0xFF241A1F.toInt()
    )

    val White = NuvioNativePalette(
        secondary = NuvioNativePrimitives.NEUTRAL_100,
        secondaryVariant = NuvioNativePrimitives.NEUTRAL_200,
        onSecondary = NuvioNativePrimitives.NEUTRAL_925,
        onSecondaryVariant = NuvioNativePrimitives.NEUTRAL_925,
        focusRing = NuvioNativePrimitives.WHITE,
        focusBackground = 0xFF303030.toInt(),
        backgroundCard = NuvioNativePrimitives.NEUTRAL_850
    )

    val Gold = NuvioNativePalette(
        secondary = 0xFFE8A91C.toInt(),
        secondaryVariant = 0xFF9A6200.toInt(),
        onSecondary = NuvioNativePrimitives.NEUTRAL_925,
        onSecondaryVariant = NuvioNativePrimitives.WHITE,
        accentGradient = goldGradient,
        focusRing = 0xFFFFD45C.toInt(),
        focusRingGradient = goldGradient,
        focusBackground = 0xFF3D2D1A.toInt(),
        background = 0xFF0F0E0B.toInt(),
        backgroundElevated = 0xFF1D1A14.toInt(),
        backgroundCard = 0xFF262116.toInt(),
        surface = 0xFF211D16.toInt(),
        surfaceVariant = 0xFF302A1D.toInt(),
        panel = 0xFF1D1A14.toInt(),
        field = 0xFF292318.toInt(),
        menu = 0xFF211D16.toInt(),
        modal = 0xFF1D1A14.toInt()
    )

    val Jade = NuvioNativePalette(
        secondary = 0xFF22D37C.toInt(),
        secondaryVariant = 0xFF0BBF9A.toInt(),
        onSecondary = NuvioNativePrimitives.NEUTRAL_925,
        onSecondaryVariant = NuvioNativePrimitives.NEUTRAL_925,
        accentGradient = jadeGradient,
        focusRing = 0xFF7BF08D.toInt(),
        focusRingGradient = jadeGradient,
        focusBackground = 0xFF153A2C.toInt(),
        background = 0xFF0B0F0D.toInt(),
        backgroundElevated = 0xFF141D18.toInt(),
        backgroundCard = 0xFF16251D.toInt(),
        surface = 0xFF17221C.toInt(),
        surfaceVariant = 0xFF203128.toInt(),
        panel = 0xFF141D18.toInt(),
        field = 0xFF1B2A22.toInt(),
        menu = 0xFF17221C.toInt(),
        modal = 0xFF141D18.toInt()
    )

    val RoseGold = NuvioNativePalette(
        secondary = 0xFFEC70A9.toInt(),
        secondaryVariant = 0xFFB75AFF.toInt(),
        onSecondary = NuvioNativePrimitives.NEUTRAL_925,
        accentGradient = roseGoldGradient,
        focusRing = 0xFFFFB37A.toInt(),
        focusRingGradient = roseGoldGradient,
        focusBackground = 0xFF442037.toInt(),
        background = 0xFF100C0F.toInt(),
        backgroundElevated = 0xFF1F161D.toInt(),
        backgroundCard = 0xFF281A24.toInt(),
        surface = 0xFF241921.toInt(),
        surfaceVariant = 0xFF34242F.toInt(),
        panel = 0xFF1F161D.toInt(),
        field = 0xFF2C1E28.toInt(),
        menu = 0xFF241921.toInt(),
        modal = 0xFF1F161D.toInt()
    )

    val ArcticBlue = NuvioNativePalette(
        secondary = 0xFF3185F5.toInt(),
        secondaryVariant = 0xFF4D55E8.toInt(),
        accentGradient = arcticBlueGradient,
        focusRing = 0xFF4DE3FF.toInt(),
        focusRingGradient = arcticBlueGradient,
        focusBackground = 0xFF172844.toInt(),
        background = 0xFF0B0E14.toInt(),
        backgroundElevated = 0xFF141A24.toInt(),
        backgroundCard = 0xFF161E2A.toInt(),
        surface = 0xFF171F2C.toInt(),
        surfaceVariant = 0xFF202B3B.toInt(),
        panel = 0xFF141A24.toInt(),
        field = 0xFF1B2533.toInt(),
        menu = 0xFF171F2C.toInt(),
        modal = 0xFF141A24.toInt()
    )

    val Graphite = NuvioNativePalette(
        secondary = 0xFFAAB2BE.toInt(),
        secondaryVariant = 0xFF687381.toInt(),
        onSecondary = NuvioNativePrimitives.NEUTRAL_925,
        accentGradient = graphiteGradient,
        focusRing = 0xFFF3F5F7.toInt(),
        focusRingGradient = graphiteGradient,
        focusBackground = 0xFF30343A.toInt(),
        background = 0xFF0C0D0F.toInt(),
        backgroundElevated = 0xFF17191D.toInt(),
        backgroundCard = 0xFF20242A.toInt(),
        surface = 0xFF1C1F23.toInt(),
        surfaceVariant = 0xFF292E35.toInt(),
        panel = 0xFF17191D.toInt(),
        field = 0xFF24282E.toInt(),
        menu = 0xFF1C1F23.toInt(),
        modal = 0xFF17191D.toInt()
    )

    private fun blendArgb(color1: Int, color2: Int, ratio: Float): Int {
        val inv = 1f - ratio
        val a = (((color1 ushr 24) and 0xFF) * inv + ((color2 ushr 24) and 0xFF) * ratio).roundToInt().coerceIn(0, 255)
        val r = (((color1 ushr 16) and 0xFF) * inv + ((color2 ushr 16) and 0xFF) * ratio).roundToInt().coerceIn(0, 255)
        val g = (((color1 ushr 8) and 0xFF) * inv + ((color2 ushr 8) and 0xFF) * ratio).roundToInt().coerceIn(0, 255)
        val b = ((color1 and 0xFF) * inv + (color2 and 0xFF) * ratio).roundToInt().coerceIn(0, 255)
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun relativeLuminance(color: Int): Double {
        fun linear(channel: Int): Double {
            val s = channel / 255.0
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        val r = linear((color ushr 16) and 0xFF)
        val g = linear((color ushr 8) and 0xFF)
        val b = linear(color and 0xFF)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    fun fromCustom(custom: CustomThemeColors): NuvioNativePalette {
        val gradient = custom.colors.map { it or 0xFF000000.toInt() }
        val accent = gradient[1]
        val brushColors = if (custom.isSolid) listOf(accent) else gradient
        fun surface(base: Int, tint: Float): Int = blendArgb(base, accent, tint)
        fun foreground(color: Int): Int =
            if (relativeLuminance(color) > 0.179) NuvioNativePrimitives.BLACK else NuvioNativePrimitives.WHITE

        return NuvioNativePalette(
            secondary = accent,
            secondaryVariant = gradient[2],
            onSecondary = foreground(accent),
            onSecondaryVariant = foreground(gradient[2]),
            accentGradient = brushColors,
            focusRing = gradient.maxBy { relativeLuminance(it) },
            focusRingGradient = brushColors,
            focusBackground = surface(0xFF242424.toInt(), 0.18f),
            background = surface(0xFF0C0D0F.toInt(), 0.025f),
            backgroundElevated = surface(0xFF17191D.toInt(), 0.045f),
            backgroundCard = surface(0xFF20242A.toInt(), 0.06f),
            surface = surface(0xFF1C1F23.toInt(), 0.05f),
            surfaceVariant = surface(0xFF292E35.toInt(), 0.06f),
            panel = surface(0xFF17191D.toInt(), 0.045f),
            field = surface(0xFF24282E.toInt(), 0.055f),
            menu = surface(0xFF1C1F23.toInt(), 0.05f),
            modal = surface(0xFF17191D.toInt(), 0.045f)
        )
    }

    fun forTheme(
        theme: AppTheme,
        customColors: CustomThemeColors = CustomThemeColors.Default
    ): NuvioNativePalette = when (theme) {
        AppTheme.CUSTOM -> fromCustom(customColors)
        AppTheme.GOLD -> Gold
        AppTheme.JADE -> Jade
        AppTheme.ROSE_GOLD -> RoseGold
        AppTheme.ARCTIC_BLUE -> ArcticBlue
        AppTheme.GRAPHITE -> Graphite
        AppTheme.CRIMSON -> Crimson
        AppTheme.OCEAN -> Ocean
        AppTheme.VIOLET -> Violet
        AppTheme.EMERALD -> Emerald
        AppTheme.AMBER -> Amber
        AppTheme.ROSE -> Rose
        AppTheme.WHITE -> White
    }
}
