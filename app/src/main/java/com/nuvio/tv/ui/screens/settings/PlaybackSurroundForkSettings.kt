@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.nuvio.tv.ui.screens.settings

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import com.nuvio.tv.R
import com.nuvio.tv.data.local.PlayerSettings
import com.nuvio.tv.data.local.custom.DeniedCodecHandling
import com.nuvio.tv.data.local.custom.SurroundChannelTarget
import com.nuvio.tv.data.local.custom.SurroundForkSettings
import com.nuvio.tv.data.local.custom.SurroundFormatMode
import com.nuvio.tv.ui.screens.player.PlayerTunnelAvSyncPolicy
import com.nuvio.tv.ui.screens.settings.fork.PlaybackSurroundForkViewModel

internal enum class SurroundForkDialog {
    SURROUND_FORMAT_MODE,
    SURROUND_CHANNEL_TARGET
}

internal typealias SurroundForkUpdate = (suspend PlaybackSurroundForkViewModel.() -> Unit) -> Unit

/**
 * Isolated UI settings module for the fork's Surround Format, IEC 61937 Passthrough,
 * Learned Audio Rejections, and Tunnel Stall controls (1B).
 * Backed by [SurroundForkSettings] and [PlaybackSurroundForkViewModel] inside the Extensions hub (3B).
 */

/** Format names in learned rejection entries ("route::GROUP"), in passthrough settings order. */
internal fun learnedRejectionFormatLabels(entries: Set<String>): String {
    val groups = entries.mapNotNull { it.substringAfterLast("::", "").takeIf { group -> group.isNotEmpty() } }.toSet()
    return listOf("AC3" to "AC-3", "EAC3" to "E-AC-3", "TRUEHD" to "TrueHD", "DTS" to "DTS", "DTS_HD" to "DTS-HD")
        .filter { (group, _) -> group in groups }
        .joinToString(", ") { (_, label) -> label }
}

/** Sound types the player plays without the video tunnel: stored for this device plus any found this run. */
internal fun rememberedTunnelStallClasses(settings: SurroundForkSettings): Set<String> =
    settings.tunnelDeadAudioClasses + PlayerTunnelAvSyncPolicy.deadAudioClasses

internal fun tunnelStallSubtitle(
    classes: Set<String>,
    remembered: (String) -> String,
    nothingRemembered: String
): String {
    val labels = PlayerTunnelAvSyncPolicy.memoLabels(classes)
    return if (labels.isEmpty()) nothingRemembered else remembered(labels.joinToString(", "))
}

@UnstableApi
@Composable
internal fun SurroundForkSettingsRows(
    surroundSettings: SurroundForkSettings,
    playerSettings: PlayerSettings,
    enabled: Boolean,
    onUpdate: SurroundForkUpdate,
    onOpenDialog: (SurroundForkDialog) -> Unit,
    initialFocusRequester: FocusRequester? = null
) {
    val context = LocalContext.current

    SettingsSectionLabel(text = stringResource(R.string.audio_surround_header))
    SettingsActionRow(
        title = stringResource(R.string.audio_surround_format_mode),
        subtitle = null,
        value = surroundFormatModeLabel(surroundSettings.surroundFormatMode),
        enabled = enabled,
        onClick = { onOpenDialog(SurroundForkDialog.SURROUND_FORMAT_MODE) },
        modifier = if (initialFocusRequester != null) Modifier.focusRequester(initialFocusRequester) else Modifier
    )

    if (surroundSettings.surroundFormatMode == SurroundFormatMode.AUTO) {
        SettingsToggleRow(
            title = stringResource(R.string.audio_surround_tv_arc_soundbar),
            subtitle = stringResource(R.string.audio_surround_tv_arc_soundbar_sub),
            checked = surroundSettings.surroundTvArcSoundbar,
            onToggle = { onUpdate { setSurroundTvArcSoundbar(!surroundSettings.surroundTvArcSoundbar) } },
            enabled = enabled && playerSettings.decoderPriority != 0
        )
    }

    if (surroundSettings.surroundFormatMode == SurroundFormatMode.MANUAL) {
        val deviceOnly = playerSettings.decoderPriority == 0
        val switchesEnabled = enabled && !deviceOnly
        val ac3ForcedByOptical = playerSettings.isForceOpticalActive
        SettingsToggleRow(
            title = stringResource(R.string.audio_surround_allow_ac3),
            subtitle = if (ac3ForcedByOptical) {
                stringResource(R.string.audio_surround_allow_ac3_sub_force_optical)
            } else {
                stringResource(R.string.audio_surround_allow_ac3_sub)
            },
            checked = surroundSettings.allowAc3Passthrough || deviceOnly || ac3ForcedByOptical,
            onToggle = { onUpdate { setAllowAc3Passthrough(!surroundSettings.allowAc3Passthrough) } },
            enabled = switchesEnabled && !ac3ForcedByOptical
        )
        SettingsToggleRow(
            title = stringResource(R.string.audio_surround_allow_eac3),
            subtitle = stringResource(R.string.audio_surround_allow_eac3_sub),
            checked = surroundSettings.allowEac3Passthrough || deviceOnly,
            onToggle = { onUpdate { setAllowEac3Passthrough(!surroundSettings.allowEac3Passthrough) } },
            enabled = switchesEnabled
        )
        SettingsToggleRow(
            title = stringResource(R.string.audio_surround_allow_truehd),
            subtitle = stringResource(R.string.audio_surround_allow_truehd_sub),
            checked = surroundSettings.allowTruehdPassthrough || deviceOnly,
            onToggle = { onUpdate { setAllowTruehdPassthrough(!surroundSettings.allowTruehdPassthrough) } },
            enabled = switchesEnabled
        )
        SettingsToggleRow(
            title = stringResource(R.string.audio_surround_allow_dts),
            subtitle = stringResource(R.string.audio_surround_allow_dts_sub),
            checked = surroundSettings.allowDtsPassthrough || deviceOnly,
            onToggle = { onUpdate { setAllowDtsPassthrough(!surroundSettings.allowDtsPassthrough) } },
            enabled = switchesEnabled
        )
        SettingsToggleRow(
            title = stringResource(R.string.audio_surround_allow_dtshd),
            subtitle = stringResource(R.string.audio_surround_allow_dtshd_sub),
            checked = surroundSettings.allowDtshdPassthrough || deviceOnly,
            onToggle = { onUpdate { setAllowDtshdPassthrough(!surroundSettings.allowDtshdPassthrough) } },
            enabled = switchesEnabled
        )
        val transcodeDenied = surroundSettings.deniedCodecHandling == DeniedCodecHandling.TRANSCODE_AC3
        SettingsToggleRow(
            title = stringResource(R.string.audio_surround_transcode_denied),
            subtitle = stringResource(R.string.audio_surround_transcode_denied_sub),
            checked = transcodeDenied && !deviceOnly,
            onToggle = { onUpdate { setTranscodeDeniedToAc3(!transcodeDenied) } },
            enabled = switchesEnabled
        )
    }

    SettingsActionRow(
        title = stringResource(R.string.audio_surround_channel_target),
        subtitle = null,
        value = surroundChannelTargetLabel(surroundSettings.surroundChannelTarget),
        enabled = enabled && playerSettings.decoderPriority != 0,
        onClick = { onOpenDialog(SurroundForkDialog.SURROUND_CHANNEL_TARGET) }
    )
    SettingsToggleRow(
        title = stringResource(R.string.audio_use_system_passthrough),
        subtitle = stringResource(R.string.audio_use_system_passthrough_sub),
        checked = surroundSettings.useSystemPassthrough,
        onToggle = { onUpdate { setUseSystemPassthrough(!surroundSettings.useSystemPassthrough) } },
        enabled = enabled
    )
    SettingsActionRow(
        title = stringResource(R.string.audio_surround_reset_iec_probe),
        subtitle = stringResource(R.string.audio_surround_reset_iec_probe_sub),
        enabled = enabled && !surroundSettings.useSystemPassthrough,
        onClick = { onUpdate { resetIecPassthroughProbe() } }
    )

    val clearedMessage = stringResource(R.string.audio_forget_rejections_done)
    val nothingLearned = stringResource(R.string.audio_forget_rejections_none)
    val learnedFormats = learnedRejectionFormatLabels(surroundSettings.audioRejectionsConfirmed)
    SettingsActionRow(
        title = stringResource(R.string.audio_forget_rejections_title),
        subtitle = stringResource(R.string.audio_forget_rejections_sub),
        value = learnedFormats.ifEmpty { nothingLearned },
        trailingIcon = null,
        enabled = enabled && learnedFormats.isNotEmpty(),
        onClick = {
            onUpdate { forgetLearnedAudioRejections() }
            Toast.makeText(context, clearedMessage, Toast.LENGTH_SHORT).show()
        }
    )

    val stallsClearedMessage = stringResource(R.string.audio_forget_tunnel_stalls_done)
    val nothingRemembered = stringResource(R.string.audio_forget_tunnel_stalls_none)
    var stallMemoCleared by remember { mutableStateOf(false) }
    val stallClasses = if (stallMemoCleared) surroundSettings.tunnelDeadAudioClasses else rememberedTunnelStallClasses(surroundSettings)
    SettingsActionRow(
        title = stringResource(R.string.audio_forget_tunnel_stalls_title),
        subtitle = tunnelStallSubtitle(
            stallClasses,
            remembered = { formats -> context.getString(R.string.audio_forget_tunnel_stalls_sub, formats) },
            nothingRemembered = nothingRemembered
        ),
        trailingIcon = null,
        enabled = enabled && stallClasses.isNotEmpty(),
        onClick = {
            stallMemoCleared = true
            onUpdate { forgetTunnelStalls() }
            Toast.makeText(context, stallsClearedMessage, Toast.LENGTH_SHORT).show()
        }
    )
}

@UnstableApi
@Composable
internal fun SurroundForkSettingsDialogs(
    dialog: SurroundForkDialog?,
    surroundSettings: SurroundForkSettings,
    onUpdate: SurroundForkUpdate,
    onDismiss: () -> Unit
) {
    when (dialog) {
        SurroundForkDialog.SURROUND_FORMAT_MODE -> SurroundFormatModeDialog(
            selectedMode = surroundSettings.surroundFormatMode,
            onModeSelected = { mode ->
                onUpdate { setSurroundFormatMode(mode) }
                onDismiss()
            },
            onDismiss = onDismiss
        )
        SurroundForkDialog.SURROUND_CHANNEL_TARGET -> SurroundChannelTargetDialog(
            selectedTarget = surroundSettings.surroundChannelTarget,
            onTargetSelected = { target ->
                onUpdate { setSurroundChannelTarget(target) }
                onDismiss()
            },
            onDismiss = onDismiss
        )
        null -> Unit
    }
}

@Composable
private fun surroundFormatModeLabel(mode: SurroundFormatMode): String = when (mode) {
    SurroundFormatMode.AUTO -> stringResource(R.string.audio_surround_mode_auto)
    SurroundFormatMode.MANUAL -> stringResource(R.string.audio_surround_mode_manual)
}

@Composable
private fun surroundChannelTargetLabel(target: SurroundChannelTarget): String = when (target) {
    SurroundChannelTarget.AUTO -> stringResource(R.string.audio_surround_channel_auto)
    SurroundChannelTarget.CH_2_0 -> stringResource(R.string.audio_surround_channel_2_0)
    SurroundChannelTarget.CH_5_1 -> stringResource(R.string.audio_surround_channel_5_1)
    SurroundChannelTarget.CH_7_1 -> stringResource(R.string.audio_surround_channel_7_1)
}

@Composable
private fun SurroundFormatModeDialog(
    selectedMode: SurroundFormatMode,
    onModeSelected: (SurroundFormatMode) -> Unit,
    onDismiss: () -> Unit
) {
    val options = listOf(
        SettingsPickerOption(
            SurroundFormatMode.AUTO,
            stringResource(R.string.audio_surround_mode_auto),
            stringResource(R.string.audio_surround_mode_auto_desc)
        ),
        SettingsPickerOption(
            SurroundFormatMode.MANUAL,
            stringResource(R.string.audio_surround_mode_manual),
            stringResource(R.string.audio_surround_mode_manual_desc)
        )
    )

    SettingsSingleChoiceDialog(
        title = stringResource(R.string.audio_surround_format_mode),
        subtitle = stringResource(R.string.audio_surround_format_dialog_subtitle),
        options = options,
        selectedValue = selectedMode,
        onOptionSelected = onModeSelected,
        onDismiss = onDismiss,
        width = 460.dp,
        maxHeight = 320.dp
    )
}

@Composable
private fun SurroundChannelTargetDialog(
    selectedTarget: SurroundChannelTarget,
    onTargetSelected: (SurroundChannelTarget) -> Unit,
    onDismiss: () -> Unit
) {
    val options = listOf(
        SettingsPickerOption(
            SurroundChannelTarget.AUTO,
            stringResource(R.string.audio_surround_channel_auto),
            stringResource(R.string.audio_surround_channel_auto_desc)
        ),
        SettingsPickerOption(
            SurroundChannelTarget.CH_2_0,
            stringResource(R.string.audio_surround_channel_2_0),
            stringResource(R.string.audio_surround_channel_2_0_desc)
        ),
        SettingsPickerOption(
            SurroundChannelTarget.CH_5_1,
            stringResource(R.string.audio_surround_channel_5_1),
            stringResource(R.string.audio_surround_channel_5_1_desc)
        ),
        SettingsPickerOption(
            SurroundChannelTarget.CH_7_1,
            stringResource(R.string.audio_surround_channel_7_1),
            stringResource(R.string.audio_surround_channel_7_1_desc)
        )
    )

    SettingsSingleChoiceDialog(
        title = stringResource(R.string.audio_surround_channel_target),
        subtitle = stringResource(R.string.audio_surround_channel_target_dialog_subtitle),
        options = options,
        selectedValue = selectedTarget,
        onOptionSelected = onTargetSelected,
        onDismiss = onDismiss,
        width = 460.dp,
        maxHeight = 420.dp
    )
}
