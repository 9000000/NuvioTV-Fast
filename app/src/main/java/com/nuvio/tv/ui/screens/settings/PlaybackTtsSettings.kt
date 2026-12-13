package com.nuvio.tv.ui.screens.settings

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nuvio.tv.R
import com.nuvio.tv.core.tts.GoogleTtsVoiceInfo
import com.nuvio.tv.core.tts.SubtitleTtsTimingCalculator
import com.nuvio.tv.data.local.PlayerPreference
import com.nuvio.tv.data.local.PlayerSettings
import com.nuvio.tv.data.local.custom.SurroundForkSettings
import com.nuvio.tv.data.local.custom.SurroundFormatMode
import com.nuvio.tv.data.local.custom.TtsSettings
import com.nuvio.tv.ui.screens.settings.fork.PlaybackTtsViewModel
import java.util.Locale
import kotlin.math.round

internal typealias TtsSettingsUpdate = (suspend PlaybackTtsViewModel.() -> Unit) -> Unit

/**
 * Isolated Playback Settings section for Offline Subtitle Narration (Google TTS).
 * Backed by [TtsSettings] and [PlaybackTtsViewModel] inside the Extensions hub (3B).
 */
@Composable
internal fun PlaybackTtsSection(
    ttsSettings: TtsSettings,
    playerSettings: PlayerSettings,
    surroundSettings: SurroundForkSettings,
    onUpdate: TtsSettingsUpdate,
    onOpenVoiceDialog: () -> Unit,
    initialFocusRequester: FocusRequester? = null
) {
    val enabled = playerSettings.playerPreference != PlayerPreference.EXTERNAL
    val isExoEngine = playerSettings.usesExoPlayerEngine

    SettingsToggleRow(
        title = stringResource(R.string.tts_enable_title),
        subtitle = stringResource(R.string.tts_enable_subtitle),
        checked = ttsSettings.enabled,
        onToggle = { onUpdate { setTtsEnabled(!ttsSettings.enabled) } },
        enabled = enabled,
        modifier = if (initialFocusRequester != null) Modifier.focusRequester(initialFocusRequester) else Modifier
    )

    if (!ttsSettings.enabled) return

    val selectedVoiceLabel = ttsSettings.voiceName?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.tts_voice_default)

    SettingsActionRow(
        title = stringResource(R.string.tts_voice_title),
        subtitle = stringResource(R.string.tts_voice_subtitle),
        value = selectedVoiceLabel,
        enabled = enabled,
        onClick = onOpenVoiceDialog
    )

    SettingsToggleRow(
        title = stringResource(R.string.tts_allow_network_fallback_title),
        subtitle = stringResource(R.string.tts_allow_network_fallback_subtitle),
        checked = ttsSettings.allowNetworkVoiceFallback,
        onToggle = { onUpdate { setTtsAllowNetworkVoiceFallback(!ttsSettings.allowNetworkVoiceFallback) } },
        enabled = enabled
    )

    SettingsActionRow(
        title = stringResource(R.string.tts_movie_volume_title),
        subtitle = stringResource(
            if (isExoEngine && ttsSettings.surroundAc3MixEnabled) {
                R.string.tts_movie_volume_center_subtitle
            } else {
                R.string.tts_movie_volume_subtitle
            }
        ),
        value = "${(ttsSettings.movieVolume * 100).toInt()}%",
        enabled = enabled,
        onClick = {
            val next = SubtitleTtsTimingCalculator.nextSteppedOption(
                SubtitleTtsTimingCalculator.MOVIE_VOLUME_STEPS,
                ttsSettings.movieVolume
            )
            onUpdate { setTtsMovieVolume(next) }
        }
    )

    if (isExoEngine && ttsSettings.surroundAc3MixEnabled) {
        val surroundPct = round(ttsSettings.surroundDuckVolume * 100f).toInt().coerceIn(0, 100)
        SliderSettingsItem(
            title = stringResource(R.string.tts_surround_duck_volume_title),
            subtitle = stringResource(R.string.tts_surround_duck_volume_subtitle),
            value = surroundPct,
            valueText = "$surroundPct%",
            minValue = 0,
            maxValue = 100,
            step = 5,
            enabled = enabled,
            onValueChange = { pct ->
                onUpdate { setTtsSurroundDuckVolume(pct / 100f) }
            }
        )
        SliderSettingsItem(
            title = stringResource(R.string.tts_surround_lead_title),
            subtitle = stringResource(R.string.tts_surround_lead_subtitle),
            value = ttsSettings.surroundLeadMs,
            valueText = "${ttsSettings.surroundLeadMs} ms",
            minValue = SubtitleTtsTimingCalculator.MIN_SURROUND_LEAD_MS,
            maxValue = SubtitleTtsTimingCalculator.MAX_SURROUND_LEAD_MS,
            step = 50,
            enabled = enabled,
            onValueChange = { ms ->
                onUpdate { setTtsSurroundLeadMs(ms) }
            }
        )
    }

    SettingsActionRow(
        title = stringResource(R.string.tts_voice_volume_title),
        subtitle = stringResource(R.string.tts_voice_volume_subtitle),
        value = "${(ttsSettings.voiceVolume * 100).toInt()}%",
        enabled = enabled,
        onClick = {
            val next = SubtitleTtsTimingCalculator.nextSteppedOption(
                SubtitleTtsTimingCalculator.VOICE_VOLUME_STEPS,
                ttsSettings.voiceVolume
            )
            onUpdate { setTtsVoiceVolume(next) }
        }
    )

    SettingsActionRow(
        title = stringResource(R.string.tts_base_speed_title),
        subtitle = null,
        value = String.format(Locale.US, "%.2fx", ttsSettings.baseSpeed),
        enabled = enabled,
        onClick = {
            val next = SubtitleTtsTimingCalculator.nextSteppedOption(
                SubtitleTtsTimingCalculator.BASE_SPEED_STEPS,
                ttsSettings.baseSpeed
            )
            onUpdate { setTtsBaseSpeed(next) }
        }
    )

    SettingsActionRow(
        title = stringResource(R.string.tts_pitch_title),
        subtitle = null,
        value = String.format(Locale.US, "%.2f", ttsSettings.pitch),
        enabled = enabled,
        onClick = {
            val next = SubtitleTtsTimingCalculator.nextSteppedOption(
                SubtitleTtsTimingCalculator.PITCH_STEPS,
                ttsSettings.pitch
            )
            onUpdate { setTtsPitch(next) }
        }
    )

    SettingsToggleRow(
        title = stringResource(R.string.tts_auto_speed_title),
        subtitle = stringResource(R.string.tts_auto_speed_subtitle),
        checked = ttsSettings.autoSpeedEnabled,
        onToggle = { onUpdate { setTtsAutoSpeedEnabled(!ttsSettings.autoSpeedEnabled) } },
        enabled = enabled
    )

    if (ttsSettings.autoSpeedEnabled) {
        SettingsActionRow(
            title = stringResource(R.string.tts_max_auto_speed_title),
            subtitle = null,
            value = String.format(Locale.US, "%.2fx", ttsSettings.maxAutoSpeed),
            enabled = enabled,
            onClick = {
                val next = SubtitleTtsTimingCalculator.nextSteppedOption(
                    SubtitleTtsTimingCalculator.MAX_AUTO_SPEED_STEPS,
                    ttsSettings.maxAutoSpeed
                )
                onUpdate { setTtsMaxAutoSpeed(next) }
            }
        )
    }

    SettingsToggleRow(
        title = stringResource(R.string.tts_wait_for_cue_title),
        subtitle = stringResource(R.string.tts_wait_for_cue_subtitle),
        checked = ttsSettings.waitForCueCompletion,
        onToggle = { onUpdate { setTtsWaitForCueCompletion(!ttsSettings.waitForCueCompletion) } },
        enabled = enabled
    )

    SettingsToggleRow(
        title = stringResource(R.string.tts_transliterate_names_title),
        subtitle = stringResource(R.string.tts_transliterate_names_subtitle),
        checked = ttsSettings.transliterateEnglishNames,
        onToggle = { onUpdate { setTtsTransliterateEnglishNames(!ttsSettings.transliterateEnglishNames) } },
        enabled = enabled
    )

    SettingsToggleRow(
        title = stringResource(R.string.tts_hide_subtitles_title),
        subtitle = stringResource(R.string.tts_hide_subtitles_subtitle),
        checked = ttsSettings.hideSubtitlesWhenEnabled,
        onToggle = { onUpdate { setTtsHideSubtitlesWhenEnabled(!ttsSettings.hideSubtitlesWhenEnabled) } },
        enabled = enabled
    )

    if (isExoEngine) {
        SettingsToggleRow(
            title = stringResource(R.string.tts_surround_ac3_mix_title),
            subtitle = stringResource(R.string.tts_surround_ac3_mix_subtitle),
            checked = ttsSettings.surroundAc3MixEnabled,
            onToggle = { onUpdate { setTtsSurroundAc3MixEnabled(!ttsSettings.surroundAc3MixEnabled) } },
            enabled = enabled
        )
        if (ttsSettings.surroundAc3MixEnabled) {
            val ac3DisabledInManual = surroundSettings.surroundFormatMode == SurroundFormatMode.MANUAL &&
                !surroundSettings.allowAc3Passthrough &&
                !playerSettings.isForceOpticalActive
            val hasSoftOverride = playerSettings.effectiveTunnelingEnabled ||
                playerSettings.effectiveDownmixEnabled ||
                playerSettings.forceOpticalPassthrough ||
                playerSettings.decoderPriority == 0
            if (ac3DisabledInManual) {
                SettingsNote(
                    text = stringResource(R.string.tts_surround_ac3_mix_manual_ac3_disabled_warning),
                    tone = SettingsNoteTone.Warning
                )
            } else if (hasSoftOverride) {
                SettingsNote(
                    text = stringResource(R.string.tts_surround_ac3_mix_override_note)
                )
            }
        }
    }

    SettingsToggleRow(
        title = stringResource(R.string.tts_auto_stereo_title),
        subtitle = stringResource(R.string.tts_auto_stereo_subtitle),
        checked = ttsSettings.autoStereoDownmix,
        onToggle = { onUpdate { setTtsAutoStereoDownmix(!ttsSettings.autoStereoDownmix) } },
        enabled = enabled
    )

    val context = LocalContext.current
    SettingsActionRow(
        title = stringResource(R.string.tts_preview_button),
        subtitle = null,
        enabled = enabled,
        onClick = {
            onUpdate { previewTtsVoice() }
            Toast.makeText(context, context.getString(R.string.tts_preview_toast), Toast.LENGTH_SHORT).show()
        }
    )

    SettingsActionRow(
        title = stringResource(R.string.tts_install_voice_title),
        subtitle = stringResource(R.string.tts_install_voice_subtitle),
        enabled = enabled,
        onClick = {
            onUpdate {
                val success = openOfflineVoiceDataInstaller()
                if (!success) {
                    Toast.makeText(context, context.getString(R.string.tts_install_voice_error), Toast.LENGTH_SHORT).show()
                }
            }
        }
    )
}

@Composable
internal fun TtsSettingsDialogs(
    showVoiceDialog: Boolean,
    ttsSettings: TtsSettings,
    onUpdate: TtsSettingsUpdate,
    onDismiss: () -> Unit,
    ttsVoices: List<GoogleTtsVoiceInfo> = emptyList()
) {
    if (!showVoiceDialog) return
    val defaultOption = SettingsPickerOption<String?>(
        value = null,
        title = stringResource(R.string.tts_voice_default)
    )
    val voiceOptions = listOf(defaultOption) + ttsVoices.map { voice ->
        SettingsPickerOption<String?>(
            value = voice.name,
            title = voice.displayName
        )
    }
    SettingsSingleChoiceDialog(
        title = stringResource(R.string.tts_voice_title),
        subtitle = stringResource(R.string.tts_voice_subtitle),
        options = voiceOptions,
        selectedValue = ttsSettings.voiceName,
        onOptionSelected = { voiceName ->
            onUpdate { setTtsVoiceName(voiceName) }
            onDismiss()
        },
        onDismiss = onDismiss,
        width = 460.dp,
        maxHeight = 400.dp
    )
}
