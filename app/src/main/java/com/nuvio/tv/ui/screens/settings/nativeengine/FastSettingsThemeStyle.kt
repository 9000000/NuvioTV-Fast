package com.nuvio.tv.ui.screens.settings.nativeengine

import android.graphics.Color as AndroidColor
import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.ColorUtils
import com.nuvio.tv.domain.model.SettingsUiStyle
import com.nuvio.tv.ui.leanback.core.resolveLeanbackTypeface
import com.nuvio.tv.ui.theme.LocalAppFont
import com.nuvio.tv.ui.theme.NuvioTheme

/**
 * Native Android View theme bridge mirroring [NuvioTheme] across all 3 [SettingsUiStyle] modes
 * (`CLASSIC`, `ZEN`, `HORIZON`) without triggering Compose recomposition during focus movement.
 */
@Immutable
internal data class FastSettingsThemeStyle(
    val uiStyle: SettingsUiStyle = SettingsUiStyle.CLASSIC,
    val backgroundArgb: Int = AndroidColor.parseColor("#0D0D0D"),
    val backgroundElevatedArgb: Int = AndroidColor.parseColor("#16161A"),
    val backgroundCardArgb: Int = AndroidColor.parseColor("#1E1E24"),
    val focusFillArgb: Int = ColorUtils.setAlphaComponent(AndroidColor.WHITE, 26),
    val selectedFillArgb: Int = ColorUtils.setAlphaComponent(AndroidColor.parseColor("#38BDF8"), 46),
    val focusRingArgb: Int = AndroidColor.WHITE,
    val borderArgb: Int = ColorUtils.setAlphaComponent(AndroidColor.WHITE, 36),
    val primaryArgb: Int = AndroidColor.WHITE,
    val secondaryArgb: Int = AndroidColor.parseColor("#38BDF8"),
    val onSecondaryArgb: Int = AndroidColor.BLACK,
    val textPrimaryArgb: Int = AndroidColor.WHITE,
    val textSecondaryArgb: Int = AndroidColor.parseColor("#A1A1AA"),
    val textTertiaryArgb: Int = AndroidColor.parseColor("#71717A"),
    val warningArgb: Int = AndroidColor.parseColor("#F59E0B"),
    val errorArgb: Int = AndroidColor.parseColor("#EF4444"),
    val successArgb: Int = AndroidColor.parseColor("#22C55E"),
    val animationsEnabled: Boolean = true,
    val typeface: Typeface? = null
) {
    val isFlat: Boolean get() = uiStyle != SettingsUiStyle.CLASSIC
    val isHorizon: Boolean get() = uiStyle == SettingsUiStyle.HORIZON
    val isZen: Boolean get() = uiStyle == SettingsUiStyle.ZEN
}

@Composable
internal fun rememberFastSettingsThemeStyle(): FastSettingsThemeStyle {
    val context = LocalContext.current
    val colors = NuvioTheme.colors
    val uiStyle = NuvioTheme.settingsUiStyle
    val animationsEnabled = NuvioTheme.animationsEnabled
    val focusRingColor = NuvioTheme.focusRing.solidColor
    val appFont = LocalAppFont.current
    val typeface = remember(context, appFont) { resolveLeanbackTypeface(context, appFont) }

    val backgroundArgb = colors.Background.toArgb()
    val backgroundElevatedArgb = colors.BackgroundElevated.toArgb()
    val backgroundCardArgb = colors.BackgroundCard.toArgb()
    val textPrimaryArgb = colors.TextPrimary.toArgb()
    val textSecondaryArgb = colors.TextSecondary.toArgb()
    val textTertiaryArgb = colors.TextTertiary.toArgb()
    val primaryArgb = colors.Primary.toArgb()
    val secondaryArgb = colors.Secondary.toArgb()
    val onSecondaryArgb = colors.OnSecondary.toArgb()
    val borderArgb = colors.Border.toArgb()
    val warningArgb = colors.Warning.toArgb()
    val errorArgb = colors.Error.toArgb()
    val successArgb = colors.Success.toArgb()
    val focusRingArgb = focusRingColor.toArgb()

    return remember(
        uiStyle,
        backgroundArgb,
        backgroundElevatedArgb,
        backgroundCardArgb,
        focusRingArgb,
        borderArgb,
        primaryArgb,
        secondaryArgb,
        onSecondaryArgb,
        textPrimaryArgb,
        textSecondaryArgb,
        textTertiaryArgb,
        warningArgb,
        errorArgb,
        successArgb,
        animationsEnabled,
        typeface
    ) {
        FastSettingsThemeStyle(
            uiStyle = uiStyle,
            backgroundArgb = backgroundArgb,
            backgroundElevatedArgb = backgroundElevatedArgb,
            backgroundCardArgb = backgroundCardArgb,
            focusFillArgb = ColorUtils.setAlphaComponent(textPrimaryArgb, 28),
            selectedFillArgb = ColorUtils.setAlphaComponent(secondaryArgb, 46),
            focusRingArgb = focusRingArgb,
            borderArgb = borderArgb,
            primaryArgb = primaryArgb,
            secondaryArgb = secondaryArgb,
            onSecondaryArgb = onSecondaryArgb,
            textPrimaryArgb = textPrimaryArgb,
            textSecondaryArgb = textSecondaryArgb,
            textTertiaryArgb = textTertiaryArgb,
            warningArgb = warningArgb,
            errorArgb = errorArgb,
            successArgb = successArgb,
            animationsEnabled = animationsEnabled,
            typeface = typeface
        )
    }
}
