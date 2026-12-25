package com.nuvio.tv.ui.dpad.theme

import android.content.Context
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.nuvio.tv.R
import com.nuvio.tv.domain.model.AppFont
import com.nuvio.tv.domain.model.AppTheme
import com.nuvio.tv.domain.model.CardDepthStyle
import com.nuvio.tv.domain.model.CustomThemeColors
import com.nuvio.tv.domain.model.PosterBorderStyle
import com.nuvio.tv.domain.model.SettingsUiStyle
import com.nuvio.tv.ui.leanback.core.LeanbackColorEngine
import com.nuvio.tv.ui.leanback.core.LeanbackThemeStyle
import java.util.concurrent.ConcurrentHashMap

/**
 * Pure Android theme token snapshot consumed by all native Views, Fragments, and DpadRecyclerView
 * ViewHolders. Zero Jetpack Compose dependency.
 */
data class NuvioNativeThemeTokens(
    val appTheme: AppTheme = AppTheme.WHITE,
    val appFont: AppFont = AppFont.INTER,
    val amoledMode: Boolean = false,
    val amoledSurfacesMode: Boolean = false,
    val settingsUiStyle: SettingsUiStyle = SettingsUiStyle.CLASSIC,
    val posterBorderStyle: PosterBorderStyle = PosterBorderStyle.Default,
    val cardDepthStyle: CardDepthStyle = CardDepthStyle(),
    val animationsEnabled: Boolean = true,
    val palette: NuvioNativePalette = NuvioNativePalettes.White,
    val typeface: Typeface? = null
) {
    private val pureBlackSurfaces: Boolean = amoledMode && amoledSurfacesMode

    val background: Int get() = if (amoledMode) NuvioNativePrimitives.BLACK else palette.background
    val backgroundElevated: Int get() = if (pureBlackSurfaces) NuvioNativePrimitives.BLACK else palette.backgroundElevated
    val backgroundCard: Int get() = if (pureBlackSurfaces) NuvioNativePrimitives.BLACK else palette.backgroundCard
    val surface: Int get() = if (pureBlackSurfaces) NuvioNativePrimitives.BLACK else palette.surface
    val surfaceVariant: Int get() = if (pureBlackSurfaces) NuvioNativePrimitives.BLACK else palette.surfaceVariant
    val panel: Int get() = if (pureBlackSurfaces) NuvioNativePrimitives.BLACK else palette.panel
    val overlay: Int get() = palette.overlay
    val field: Int get() = if (pureBlackSurfaces) NuvioNativePrimitives.BLACK else palette.field
    val menu: Int get() = if (pureBlackSurfaces) NuvioNativePrimitives.BLACK else palette.menu
    val modal: Int get() = if (pureBlackSurfaces) NuvioNativePrimitives.BLACK else palette.modal
    val playerOverlay: Int get() = palette.playerOverlay
    val divider: Int get() = NuvioNativePrimitives.NEUTRAL_750

    val primary: Int get() = NuvioNativePrimitives.NEUTRAL_500
    val secondary: Int get() = palette.secondary
    val secondaryVariant: Int get() = palette.secondaryVariant
    val onSecondary: Int get() = palette.onSecondary
    val focusRing: Int get() = palette.focusRing
    val focusRingGradient: List<Int> get() = palette.focusRingGradient
    val focusBackground: Int get() = palette.focusBackground

    val textPrimary: Int get() = NuvioNativePrimitives.WHITE
    val textSecondary: Int get() = NuvioNativePrimitives.NEUTRAL_400
    val textTertiary: Int get() = NuvioNativePrimitives.NEUTRAL_600
    val textDisabled: Int get() = NuvioNativePrimitives.NEUTRAL_700
    val textInverse: Int get() = NuvioNativePrimitives.NEUTRAL_925

    val rating: Int get() = NuvioNativePrimitives.RATING
    val error: Int get() = NuvioNativePrimitives.ERROR
    val warning: Int get() = NuvioNativePrimitives.WARNING
    val success: Int get() = NuvioNativePrimitives.SUCCESS
    val info: Int get() = NuvioNativePrimitives.INFO
    val watched: Int get() = NuvioNativePrimitives.SUCCESS
    val cached: Int get() = NuvioNativePrimitives.BLUE_300
    val torrent: Int get() = NuvioNativePrimitives.TORRENT
    val premium: Int get() = NuvioNativePrimitives.PREMIUM
    val border: Int get() = NuvioNativePrimitives.NEUTRAL_750

    val posterFocusRingSolidColor: Int
        get() = when (posterBorderStyle) {
            PosterBorderStyle.THEME -> palette.focusRing
            PosterBorderStyle.POSTER_COLOR -> LeanbackColorEngine.defaultFallbackColor
            PosterBorderStyle.RAINBOW -> NuvioNativePrimitives.POSTER_RAINBOW_COLORS.first()
            PosterBorderStyle.PRISM -> 0xFFEAF2FF.toInt()
            PosterBorderStyle.SOLID_WHITE -> NuvioNativePrimitives.WHITE
            PosterBorderStyle.SOLID_RED -> 0xFFFF2A55.toInt()
            PosterBorderStyle.SOLID_BLUE -> 0xFF2B7FFF.toInt()
            PosterBorderStyle.SOLID_GOLD -> 0xFFFFD000.toInt()
            PosterBorderStyle.NONE -> NuvioNativePrimitives.TRANSPARENT
        }

    val posterFocusRingGradientColors: List<Int>
        get() = when (posterBorderStyle) {
            PosterBorderStyle.THEME -> palette.focusRingGradient
            PosterBorderStyle.RAINBOW -> NuvioNativePrimitives.POSTER_RAINBOW_COLORS
            PosterBorderStyle.PRISM -> NuvioNativePrimitives.POSTER_PRISM_COLORS
            PosterBorderStyle.POSTER_COLOR,
            PosterBorderStyle.SOLID_WHITE,
            PosterBorderStyle.SOLID_RED,
            PosterBorderStyle.SOLID_BLUE,
            PosterBorderStyle.SOLID_GOLD -> listOf(posterFocusRingSolidColor)
            PosterBorderStyle.NONE -> listOf(NuvioNativePrimitives.TRANSPARENT)
        }

    fun toDpadThemeStyle(borderWidthDp: Float = 2.5f): LeanbackThemeStyle {
        val hideBorder = posterBorderStyle == PosterBorderStyle.NONE
        return LeanbackThemeStyle(
            placeholderColor = backgroundCard,
            avatarPlaceholderColor = surface,
            titleColor = textPrimary,
            subtitleColor = textSecondary,
            accentColor = secondary,
            focusRingColor = posterFocusRingSolidColor,
            focusGradientColors = if (hideBorder) emptyList() else posterFocusRingGradientColors,
            posterBorderStyle = posterBorderStyle,
            hideFocusBorder = hideBorder,
            borderWidthDp = borderWidthDp,
            appFont = appFont,
            typeface = typeface
        )
    }

    companion object {
        private val typefaceCache = ConcurrentHashMap<AppFont, Typeface>()

        fun resolveTypeface(context: Context, appFont: AppFont): Typeface? {
            typefaceCache[appFont]?.let { return it }
            val fontRes = when (appFont) {
                AppFont.INTER -> R.font.inter_variable
                AppFont.DM_SANS -> R.font.dm_sans_variable
                AppFont.OPEN_SANS -> R.font.opensans_variable
            }
            return runCatching {
                ResourcesCompat.getFont(context, fontRes)?.also { typefaceCache[appFont] = it }
            }.getOrNull()
        }

        fun create(
            context: Context?,
            appTheme: AppTheme,
            customThemeColors: CustomThemeColors = CustomThemeColors.Default,
            appFont: AppFont = AppFont.INTER,
            amoledMode: Boolean = false,
            amoledSurfacesMode: Boolean = false,
            settingsUiStyle: SettingsUiStyle = SettingsUiStyle.CLASSIC,
            posterBorderStyle: PosterBorderStyle = PosterBorderStyle.Default,
            cardDepthStyle: CardDepthStyle = CardDepthStyle(),
            animationsEnabled: Boolean = true
        ): NuvioNativeThemeTokens {
            val palette = NuvioNativePalettes.forTheme(appTheme, customThemeColors)
            val tf = context?.let { resolveTypeface(it, appFont) }
            return NuvioNativeThemeTokens(
                appTheme = appTheme,
                appFont = appFont,
                amoledMode = amoledMode,
                amoledSurfacesMode = amoledSurfacesMode,
                settingsUiStyle = settingsUiStyle,
                posterBorderStyle = posterBorderStyle,
                cardDepthStyle = cardDepthStyle,
                animationsEnabled = animationsEnabled,
                palette = palette,
                typeface = tf
            )
        }
    }
}
